package com.opendoc.scanner.core.database

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import com.opendoc.scanner.core.database.dao.AnnotationDao
import com.opendoc.scanner.core.database.dao.AssetDao
import com.opendoc.scanner.core.database.dao.DocumentDao
import com.opendoc.scanner.core.database.dao.FolderDao
import com.opendoc.scanner.core.database.dao.PageDao
import com.opendoc.scanner.core.database.dao.QrHistoryDao
import com.opendoc.scanner.core.database.dao.TagDao
import com.opendoc.scanner.core.database.entity.DocumentEntity
import com.opendoc.scanner.core.database.entity.DocumentTagCrossRef
import com.opendoc.scanner.core.database.entity.FolderEntity
import com.opendoc.scanner.core.database.entity.PageAnnotationEntity
import com.opendoc.scanner.core.database.entity.PageEntity
import com.opendoc.scanner.core.database.entity.PageOcrFtsEntity
import com.opendoc.scanner.core.database.entity.QrHistoryEntity
import com.opendoc.scanner.core.database.entity.SignatureStampEntity
import com.opendoc.scanner.core.database.entity.TagEntity

@Database(
    entities = [
        FolderEntity::class,
        DocumentEntity::class,
        PageEntity::class,
        PageAnnotationEntity::class,
        TagEntity::class,
        DocumentTagCrossRef::class,
        PageOcrFtsEntity::class,
        SignatureStampEntity::class,
        QrHistoryEntity::class
    ],
    version = 1,
    exportSchema = false
)
abstract class OpenDocDatabase : RoomDatabase() {
    abstract fun folderDao(): FolderDao
    abstract fun documentDao(): DocumentDao
    abstract fun pageDao(): PageDao
    abstract fun tagDao(): TagDao
    abstract fun annotationDao(): AnnotationDao
    abstract fun assetDao(): AssetDao
    abstract fun qrHistoryDao(): QrHistoryDao

    companion object {
        const val DB_NAME = "opendoc_scanner.db"

        fun create(context: Context): OpenDocDatabase = Room.databaseBuilder(
            context.applicationContext,
            OpenDocDatabase::class.java,
            DB_NAME
        ).build()
    }
}
