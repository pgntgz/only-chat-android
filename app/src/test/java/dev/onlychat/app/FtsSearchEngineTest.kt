package dev.onlychat.app

import androidx.sqlite.SQLiteConnection
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import androidx.sqlite.execSQL
import dev.onlychat.app.data.db.OnlyChatDatabase
import dev.onlychat.app.data.search.CjkSearchNormalizer
import dev.onlychat.app.data.search.FtsQueryCompiler
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FtsSearchEngineTest {

    private fun withIndexedFts(
        docs: List<Triple<String, String, String>>, // (variantId, convId, text)
        block: (SQLiteConnection) -> Unit
    ) {
        val driver = BundledSQLiteDriver()
        val conn = driver.open(":memory:")
        try {
            conn.execSQL(OnlyChatDatabase.CREATE_FTS5_SQL)
            val ins = conn.prepare(
                "INSERT INTO message_search_fts (variantId, nodeId, conversationId, assistantId, titleTokens, contentTokens) VALUES (?, ?, ?, 'a1', '', ?)"
            )
            try {
                for ((vid, cid, text) in docs) {
                    ins.reset()
                    ins.bindText(1, vid)
                    ins.bindText(2, "n_$vid")
                    ins.bindText(3, cid)
                    ins.bindText(4, CjkSearchNormalizer.normalizeForIndex(text))
                    ins.step()
                }
            } finally {
                ins.close()
            }
            block(conn)
        } finally {
            conn.close()
        }
    }

    private fun matchVariants(conn: SQLiteConnection, ftsExpr: String): Set<String> {
        val stmt = conn.prepare("SELECT variantId FROM message_search_fts WHERE message_search_fts MATCH ?")
        return try {
            stmt.bindText(1, ftsExpr)
            val out = LinkedHashSet<String>()
            while (stmt.step()) out.add(stmt.getText(0))
            out
        } finally {
            stmt.close()
        }
    }

    @Test
    fun rejectsSingleCharFalsePositivesWithPhraseQuery() {
        withIndexedFts(
            listOf(
                Triple("good", "c1", "我们今天讨论中国人工智能发展"),
                Triple("false_pos", "c2", "中午去参加一个国际会议讨论路线")
            )
        ) { conn ->
            val compiled = FtsQueryCompiler.compileTerms("中国")
            val expr = FtsQueryCompiler.compileExactAnd(compiled)
            assertEquals("\"中 国\"", expr)
            val hits = matchVariants(conn, expr)
            assertEquals(setOf("good"), hits)
            assertFalse("Unigram false positive MUST be rejected", "false_pos" in hits)
        }
    }

    @Test
    fun supportsSingleCharTwoCharUnorderedMultiTermAndLatinPrefix() {
        withIndexedFts(
            listOf(
                Triple("cat", "c1", "养了一只橘猫"),
                Triple("or_route", "c2", "在 OpenRouter 里开启缓存和便宜优先路由"),
                Triple("other", "c3", "今天天气不错")
            )
        ) { conn ->
            assertEquals(
                setOf("cat"),
                matchVariants(conn, FtsQueryCompiler.compileExactAnd(FtsQueryCompiler.compileTerms("猫")))
            )
            assertEquals(
                setOf("or_route"),
                matchVariants(conn, FtsQueryCompiler.compileExactAnd(FtsQueryCompiler.compileTerms("路由 缓存")))
            )
            assertEquals(
                setOf("or_route"),
                matchVariants(conn, FtsQueryCompiler.compileExactAnd(FtsQueryCompiler.compileTerms("openr 缓存")))
            )
        }
    }

    @Test
    fun foldsTraditionalAndSimplifiedChinese() {
        withIndexedFts(
            listOf(
                Triple("simp", "c1", "设置缓存策略与网络路由"),
                Triple("trad", "c2", "設定緩存與網路代理")
            )
        ) { conn ->
            val exprTradQuery = FtsQueryCompiler.compileExactAnd(FtsQueryCompiler.compileTerms("緩存"))
            val hits = matchVariants(conn, exprTradQuery)
            assertEquals(setOf("simp", "trad"), hits)
        }
    }

    @Test
    fun fuzzy2GramFallbackRecallsImperfectLongPhrase() {
        withIndexedFts(
            listOf(
                Triple("target", "c1", "关于开放路由与本地缓存策略的讨论"),
                Triple("noise", "c2", "昨天去公园散步")
            )
        ) { conn ->
            val compiled = FtsQueryCompiler.compileTerms("开放路由缓存")
            // Exact adjacent phrase won't match because of "与本地" between 路由 and 缓存
            val exactHits = matchVariants(conn, FtsQueryCompiler.compileExactAnd(compiled))
            assertTrue(exactHits.isEmpty())

            // Fuzzy 2-gram fallback MUST recall target and reject noise
            val fuzzyPlan = FtsQueryCompiler.compileFuzzyBigrams(compiled)
            assertNotNull(fuzzyPlan)
            assertTrue(fuzzyPlan!!.probes.size >= 4)
            assertTrue("Minimum granularity locked at 2-gram", fuzzyPlan.probes.all { it.displayText.length >= 2 })

            val fuzzyHits = matchVariants(conn, fuzzyPlan.ftsMatchExpr)
            assertEquals(setOf("target"), fuzzyHits)
        }
    }

    @Test
    fun crossMessageIntersectionConceptWorks() {
        withIndexedFts(
            listOf(
                Triple("m1", "c_cross", "我们来讨论一下 OpenRouter 的价格策略"),
                Triple("m2", "c_cross", "还有 Google AI Studio 的缓存费用"),
                Triple("m3", "c_only_one", "只提到 OpenRouter")
            )
        ) { conn ->
            val terms = FtsQueryCompiler.compileTerms("OpenRouter 缓存")
            // L1 single-message fails
            assertTrue(matchVariants(conn, FtsQueryCompiler.compileExactAnd(terms)).isEmpty())
            // L2 conversation-level intersection succeeds for c_cross
            val convs0 = matchVariants(conn, terms[0].ftsExpr)
            val convs1 = matchVariants(conn, terms[1].ftsExpr)
            assertTrue("m1" in convs0 && "m3" in convs0)
            assertTrue("m2" in convs1)
        }
    }
}
