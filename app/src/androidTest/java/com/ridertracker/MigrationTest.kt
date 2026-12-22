package com.ridertracker

import androidx.room.testing.MigrationTestHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.*
import org.junit.Assert.*
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class MigrationTest {
    @get:Rule val helper = MigrationTestHelper(InstrumentationRegistry.getInstrumentation(),RiderDatabase::class.java.canonicalName!!,FrameworkSQLiteOpenHelperFactory())
    @Test fun expenseMigrationPreservesLegacyFields() {
        helper.createDatabase("migration-test",1).apply {
            execSQL("INSERT INTO expenses (id,day,time,paise,litres,pricePaise,odometerKm,notes) VALUES ('legacy','2026-12-22','09:30',15025,1.5,10000,12345,'keep this')")
            close()
        }
        helper.runMigrationsAndValidate("migration-test",2,true,MIGRATION_1_2).use { db ->
            db.query("SELECT * FROM expenses WHERE id='legacy'").use {
                assertTrue(it.moveToFirst()); assertEquals(15025,it.getLong(it.getColumnIndexOrThrow("paise")))
                assertEquals("keep this",it.getString(it.getColumnIndexOrThrow("notes")))
                assertEquals(1.5,it.getDouble(it.getColumnIndexOrThrow("litres")),0.0)
                assertTrue(it.isNull(it.getColumnIndexOrThrow("trackingStartMs"))); assertTrue(it.isNull(it.getColumnIndexOrThrow("trackingEndMs")))
            }
        }
    }
}
