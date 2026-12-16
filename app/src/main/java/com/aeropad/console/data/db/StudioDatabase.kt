package com.aeropad.console.data.db

import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext

/** The original AeroPad schema, with native SQLite and observable, IO-dispatched DAOs. */
class StudioDatabase(context: Context) : SQLiteOpenHelper(context, "aeropad.db", null, 3) {
    private val generation = MutableStateFlow(0L)
    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL("CREATE TABLE layout_profiles(id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,name TEXT NOT NULL,layoutJson TEXT NOT NULL,isBuiltIn INTEGER NOT NULL,createdAt INTEGER NOT NULL,updatedAt INTEGER NOT NULL)")
        db.execSQL("CREATE TABLE macros(id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,name TEXT NOT NULL,stepsJson TEXT NOT NULL,createdAt INTEGER NOT NULL)")
        createGamepads(db)
    }
    private fun createGamepads(db: SQLiteDatabase) = db.execSQL("CREATE TABLE IF NOT EXISTS gamepad_profiles(id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,name TEXT NOT NULL,layoutJson TEXT NOT NULL,isBuiltIn INTEGER NOT NULL,updatedAt INTEGER NOT NULL)")
    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        if (oldVersion < 2) createGamepads(db)
        if (oldVersion < 3) db.execSQL("DROP TABLE IF EXISTS skins")
    }
    private fun Cursor.n(key: String) = getLong(getColumnIndexOrThrow(key))
    private fun Cursor.s(key: String) = getString(getColumnIndexOrThrow(key))
    private fun layout(c: Cursor) = with(c) { LayoutProfileEntity(n("id"),s("name"),s("layoutJson"),n("isBuiltIn") != 0L,n("createdAt"),n("updatedAt")) }
    private fun macro(c: Cursor) = with(c) { MacroEntity(n("id"),s("name"),s("stepsJson"),n("createdAt")) }
    private fun gamepad(c: Cursor) = with(c) { GamepadProfileEntity(n("id"),s("name"),s("layoutJson"),n("isBuiltIn") != 0L,n("updatedAt")) }
    private fun <T> list(table: String, sort: String, read: (Cursor) -> T): Flow<List<T>> = generation.map {
        readableDatabase.query(table, null, null, null, null, null, sort).use { c -> buildList { while (c.moveToNext()) add(read(c)) } }
    }.distinctUntilChanged().flowOn(Dispatchers.IO)
    private suspend fun <T> get(table: String, id: Long, read: (Cursor) -> T): T? = withContext(Dispatchers.IO) {
        readableDatabase.query(table,null,"id=?",arrayOf(id.toString()),null,null,null).use { if(it.moveToFirst()) read(it) else null }
    }
    private suspend fun put(table: String,id: Long, values: ContentValues): Long = withContext(Dispatchers.IO) {
        if(id > 0) values.put("id", id)
        val result = writableDatabase.insertWithOnConflict(table,null,values,SQLiteDatabase.CONFLICT_REPLACE)
        check(result != -1L) { "Unable to save this item" }
        generation.update { it + 1 }; result
    }
    private suspend fun remove(table: String,id: Long,builtInGuard: Boolean) = withContext(Dispatchers.IO) {
        writableDatabase.delete(table,if(builtInGuard) "id=? AND isBuiltIn=0" else "id=?", arrayOf(id.toString())); generation.update { it + 1 }
    }
    private suspend fun sizeOf(table: String): Int = withContext(Dispatchers.IO) {
        readableDatabase.rawQuery("SELECT COUNT(*) FROM $table",null).use { it.moveToFirst(); it.getInt(0) }
    }
    val layouts: LayoutProfileDao = object : LayoutProfileDao {
        override fun observeAll() = list("layout_profiles","updatedAt DESC, id DESC",::layout)
        override suspend fun byId(id: Long) = get("layout_profiles", id, ::layout)
        override suspend fun upsert(profile: LayoutProfileEntity) = put("layout_profiles",profile.id, ContentValues().apply {
            put("name",profile.name); put("layoutJson",profile.layoutJson); put("isBuiltIn",profile.isBuiltIn); put("createdAt",profile.createdAt); put("updatedAt",profile.updatedAt)
        })
        override suspend fun update(profile: LayoutProfileEntity) { upsert(profile) }
        override suspend fun deleteById(id: Long) = remove("layout_profiles", id, true)
        override suspend fun count() = sizeOf("layout_profiles")
        override suspend fun allNames(): List<String> = withContext(Dispatchers.IO) { readableDatabase.rawQuery("SELECT name FROM layout_profiles",null).use { c -> buildList { while(c.moveToNext()) add(c.getString(0)) } } }
    }
    val gamepads: GamepadProfileDao = object : GamepadProfileDao {
        override fun observeAll() = list("gamepad_profiles","updatedAt DESC, id DESC",::gamepad)
        override suspend fun byId(id: Long) = get("gamepad_profiles", id, ::gamepad)
        override suspend fun upsert(profile: GamepadProfileEntity) = put("gamepad_profiles",profile.id, ContentValues().apply {
            put("name",profile.name); put("layoutJson",profile.layoutJson); put("isBuiltIn",profile.isBuiltIn); put("updatedAt",profile.updatedAt)
        })
        override suspend fun deleteById(id: Long) = remove("gamepad_profiles",id,true)
        override suspend fun count() = sizeOf("gamepad_profiles")
    }
    val macros: MacroDao = object : MacroDao {
        override fun observeAll() = list("macros","createdAt DESC, id DESC",::macro)
        override suspend fun byId(id: Long) = get("macros", id, ::macro)
        override suspend fun upsert(macro: MacroEntity) = put("macros",macro.id,ContentValues().apply {
            put("name",macro.name); put("stepsJson",macro.stepsJson); put("createdAt",macro.createdAt)
        })
        override suspend fun delete(macro: MacroEntity) = remove("macros",macro.id,false)
    }
}
