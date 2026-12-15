package com.biblia.estudio.data.user

import android.content.Context
import androidx.room.AutoMigration
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [Highlight::class, VerseNote::class, Bookmark::class, UserTopic::class, TopicVerse::class, Tag::class, TagVerse::class,
        ChapterRead::class, PlanEnrollment::class, PlanDayDone::class, ActivityDay::class, QuizDay::class, DevotionalDone::class, Study::class, LessonReflection::class, MemoryVerse::class, WordHighlight::class, JournalEntry::class, PointAward::class, QuizSeen::class],
    version = 7, exportSchema = true,
    autoMigrations = [AutoMigration(from = 1, to = 2), AutoMigration(from = 2, to = 3), AutoMigration(from = 3, to = 4), AutoMigration(from = 4, to = 5), AutoMigration(from = 5, to = 6), AutoMigration(from = 6, to = 7)]
)
abstract class UserDatabase : RoomDatabase() {
    abstract fun dao(): UserDao
    companion object {
        fun create(context: Context): UserDatabase =
            Room.databaseBuilder(context, UserDatabase::class.java, "user_data.db").build()
    }
}
