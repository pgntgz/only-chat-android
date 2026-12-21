package dev.onlychat.app.data.sync

import android.content.Context
import android.net.Uri

object SyncAdapterFactory {
    fun create(context: Context, config: SyncConfig, secrets: SyncSecrets): RemoteStorageAdapter {
        return when (config.backendType) {
            SyncBackendType.WEBDAV -> {
                require(config.webDavUrl.isNotBlank()) { "请填写 WebDAV 服务器地址" }
                WebDavStorageAdapter(
                    baseUrl = config.webDavUrl,
                    username = config.webDavUsername,
                    password = secrets.webDavPassword
                )
            }
            SyncBackendType.S3 -> {
                require(config.s3Endpoint.isNotBlank()) { "请填写 S3 / Cloudflare R2 Endpoint" }
                require(config.s3Bucket.isNotBlank()) { "请填写 Bucket 名称" }
                require(secrets.s3AccessKeyId.isNotBlank() && secrets.s3SecretAccessKey.isNotBlank()) {
                    "请填写 Access Key ID 与 Secret Access Key"
                }
                S3StorageAdapter(
                    endpoint = config.s3Endpoint,
                    bucket = config.s3Bucket,
                    region = config.s3Region.ifBlank { "auto" },
                    prefix = config.s3Prefix,
                    accessKeyId = secrets.s3AccessKeyId,
                    secretAccessKey = secrets.s3SecretAccessKey,
                    usePathStyle = config.s3UsePathStyle
                )
            }
            SyncBackendType.SYNCTHING_SAF -> {
                require(config.safTreeUri.isNotBlank()) { "请先选择 Syncthing 同步文件夹" }
                SyncthingSafAdapter(context, Uri.parse(config.safTreeUri))
            }
            SyncBackendType.NONE -> throw IllegalStateException("请先选择远端同步后端")
        }
    }
}
