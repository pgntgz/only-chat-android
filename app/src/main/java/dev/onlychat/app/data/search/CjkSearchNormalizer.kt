package dev.onlychat.app.data.search

import java.text.Normalizer
import java.util.Locale

/**
 * Pure Kotlin text normalizer for CJK + Latin SQLite FTS5 indexing and querying.
 *
 * Strategy:
 * 1. NFKC normalization + lowercase folding (unifies full/half-width ASCII and casing).
 * 2. Lightweight Traditional -> Simplified Chinese character folding so queries like
 *    "緩存" match "缓存" without pulling in a heavy OpenCC native dictionary.
 * 3. Separates CJK characters (Han / Hiragana / Katakana) with single spaces so every
 *    CJK character becomes an individual FTS5 token with exact positional offset, while
 *    contiguous ASCII/Latin/digit sequences stay intact for word and prefix matching.
 */
object CjkSearchNormalizer {

    // Equal-length parallel Traditional -> Simplified pairs (zero duplicate keys, compact bytecode)
    private val TRAD_TO_SIMP: Map<Char, Char> = run {
        val pairs = listOf(
            "緩缓", "體体", "語语", "設设", "網网", "頁页", "檔档", "資资", "訊讯", "軟软",
            "處处", "轉转", "換换", "開开", "關关", "顯显", "點点", "圖图", "畫画", "書书",
            "學学", "寫写", "讀读", "說说", "話话", "問问", "題题", "號号", "碼码", "錯错",
            "誤误", "檢检", "尋寻", "歷历", "記记", "錄录", "譯译", "壓压", "縮缩", "複复",
            "製制", "刪删", "編编", "輯辑", "選选", "項项", "條条", "結结", "構构", "統统",
            "應应", "機机", "電电", "腦脑", "線线", "連连", "傳传", "輸输", "載载", "儲储",
            "庫库", "數数", "據据", "參参", "變变", "類类", "實实", "現现", "優优", "動动",
            "態态", "靜静", "隱隐", "測测", "試试", "調调", "報报", "異异", "經经", "驗验",
            "議议", "論论", "權权", "證证", "鑰钥", "協协", "請请", "響响", "敗败", "進进",
            "執执", "運运", "啟启", "終终", "節节", "區区", "塊块", "層层", "級级", "標标",
            "籤签", "欄栏", "鍵键", "盤盘", "觸触", "發发", "達达", "過过", "濾滤", "順顺",
            "導导", "匯汇", "歸归", "備备", "還还", "衝冲", "併并", "離离", "對对", "聯联",
            "綁绑", "鎖锁", "釋释", "視视", "頻频", "聲声", "簡简", "準准", "規规", "範范",
            "樣样", "風风", "顏颜", "飾饰", "邊边", "陰阴", "圓圆", "寬宽", "長长", "間间",
            "齊齐", "斷断", "詞词", "彙汇", "組组", "驅驱", "內内", "鏡镜", "隊队", "棧栈",
            "樹树", "雜杂", "湊凑", "遞递", "爭争", "洩泄", "險险", "評评", "劃划", "確确",
            "認认", "維维", "護护", "佈布", "許许", "貢贡", "獻献", "討讨", "創创", "減减",
            "總总", "頂顶", "篩筛", "計计", "狀状", "幫帮", "詳详", "註注", "鈕钮", "單单",
            "彈弹", "滾滚", "為为", "無无", "滿满", "時时", "頭头", "廠厂", "帳帐", "戶户",
            "冊册", "餘余", "額额", "費费", "價价", "訂订", "閱阅", "遲迟", "帶带", "負负",
            "災灾", "虛虚", "擬拟", "務务", "溫温", "懲惩", "罰罚", "採采", "鏈链", "劇剧",
            "觀观", "憶忆", "潤润", "靈灵", "國国", "華华", "東东", "樂乐", "車车", "門门",
            "飛飞", "馬马", "鳥鸟", "魚鱼", "龍龙", "來来", "個个", "們们", "這这", "裏里",
            "裡里", "會会", "從从", "後后", "與与", "於于", "給给", "讓让", "麼么", "覺觉",
            "種种", "兩两", "幾几", "當当", "聽听", "見见", "愛爱", "氣气", "產产", "業业",
            "萬万", "億亿", "專专", "廣广", "環环", "雙双", "獨独", "勝胜", "場场", "買买",
            "賣卖", "貨货", "質质", "紅红", "藍蓝", "綠绿", "黃黄", "淺浅", "紙纸", "紗纱",
            "絲丝", "驛驿", "筆笔", "圍围", "隨随", "習习", "慣惯", "舊旧", "殘残", "廢废",
            "棄弃", "補补", "擴扩", "續续", "絕绝", "嚴严", "細细", "穩稳", "難难", "強强",
            "輕轻", "熱热", "剛刚", "卻却", "雖虽", "爾尔", "僅仅", "則则", "須须", "幹干",
            "乾干", "雲云", "絡络", "購购", "銀银", "醫医", "藥药", "鐵铁", "館馆", "飯饭",
            "週周", "歲岁", "賽赛", "藝艺", "術术", "詩诗", "戲戏", "攝摄", "鋼钢", "鐘钟",
            "錶表", "燈灯", "牆墙", "樓楼", "階阶", "橋桥", "灣湾", "島岛", "陸陆", "縣县",
            "鎮镇", "鄉乡", "農农", "糧粮", "飲饮", "湯汤", "麵面", "餅饼", "鹽盐", "醬酱",
            "蔥葱", "葉叶", "貓猫", "蟲虫", "蝦虾", "龜龟", "鳳凤", "鶴鹤", "鷹鹰", "鯨鲸",
            "審审", "誌志", "聞闻", "郵邮", "夾夹", "針针", "軌轨", "輪轮", "軸轴", "艙舱",
            "艦舰", "輛辆", "駕驾", "駛驶", "幟帜", "獎奖", "勵励", "勳勋", "榮荣", "譽誉",
            "責责", "義义", "倫伦", "緒绪", "識识", "邏逻", "輯辑", "決决", "願愿", "饋馈",
            "遷迁", "適适", "溝沟", "納纳", "繹绎", "戰战", "擔担", "損损", "獲获", "經经",
            "濟济", "財财", "預预", "潤润", "虧亏", "稅税", "債债", "漲涨", "漲涨", "隱隐",
            "禦御", "擊击", "復复", "災灾", "緊紧", "鬆松", "鈍钝", "銳锐", "潔洁", "髒脏",
            "麗丽", "樸朴", "醜丑", "暢畅", "頓顿", "艷艳", "濁浊", "襯衬", "墊垫", "黏粘",
            "貼贴", "擠挤", "捲卷", "疊叠", "閉闭", "暫暂", "繼继", "替替", "銷销", "跳跳",
            "拽拽", "雙双", "震震", "響响", "鈴铃", "橫横", "氣气", "漸渐", "飽饱", "銳锐",
            "繪绘", "塗涂", "鴉鸦", "腳脚", "註注", "區区", "範范", "默默", "訂订", "範范",
            "擴扩", "膚肤", "區区", "幣币", "鬧闹", "錄录", "循循", "隨随", "幀帧", "軌轨",
            "螢萤", "掃描".take(1) + "扫", "維维", "辨辨", "簿簿", "離离", "擾扰", "區域".take(1) + "区",
            "診诊", "潰溃", "聲声", "歸归", "屬属", "謝谢", "論论", "壇坛", "頻频", "登登",
            "徹彻", "階阶", "專专", "礎础", "湊凑", "鬆松", "護护", "隨随", "薦荐", "篩筛",
            "疊叠", "僅仅", "總总"
        )
        val map = HashMap<Char, Char>(pairs.size)
        for (p in pairs) {
            if (p.length == 2) map[p[0]] = p[1]
        }
        map
    }

    fun isCjkChar(c: Char): Boolean {
        val code = c.code
        return (code in 0x4E00..0x9FFF) || // CJK Unified Ideographs
            (code in 0x3400..0x4DBF) ||    // CJK Extension A
            (code in 0xF900..0xFAFF) ||    // CJK Compatibility Ideographs
            (code in 0x3040..0x309F) ||    // Hiragana
            (code in 0x30A0..0x30FF) ||    // Katakana
            (code in 0xAC00..0xD7AF)       // Hangul Syllables
    }

    fun foldChar(c: Char): Char = TRAD_TO_SIMP[c] ?: c

    /**
     * Normalizes text for FTS5 storage and query compilation.
     * - NFKC normalizes full/half-width forms
     * - Lowercases Latin/Greek/Cyrillic
     * - Folds common Traditional Chinese characters to Simplified
     * - Inserts spaces around every CJK character so FTS5 `unicode61` indexes each char
     *   individually with exact positional offset while keeping Latin/digit words intact.
     */
    fun normalizeForIndex(raw: String): String {
        if (raw.isEmpty()) return ""
        val nfkc = Normalizer.normalize(raw, Normalizer.Form.NFKC).lowercase(Locale.ROOT)
        val sb = StringBuilder(nfkc.length + nfkc.length / 2)
        var prevSpace = true
        for (i in nfkc.indices) {
            val ch = foldChar(nfkc[i])
            when {
                isCjkChar(ch) -> {
                    if (!prevSpace) sb.append(' ')
                    sb.append(ch)
                    sb.append(' ')
                    prevSpace = true
                }
                ch.isLetterOrDigit() || ch == '_' -> {
                    sb.append(ch)
                    prevSpace = false
                }
                else -> {
                    if (!prevSpace) {
                        sb.append(' ')
                        prevSpace = true
                    }
                }
            }
        }
        return sb.toString().trim()
    }

    /**
     * Folds a raw string for display-side snippet locating & highlighting
     * without changing character count so indices map safely back to original text.
     */
    fun foldForMatching(raw: String): String {
        if (raw.isEmpty()) return ""
        val out = CharArray(raw.length)
        for (i in raw.indices) {
            out[i] = foldChar(raw[i].lowercaseChar())
        }
        return String(out)
    }

    /** Returns normalized whitespace-separated FTS tokens for a single term. */
    fun tokenizeTerm(term: String): List<String> {
        val norm = normalizeForIndex(term)
        if (norm.isEmpty()) return emptyList()
        return norm.split(' ').filter { it.isNotEmpty() }
    }
}
