package com.aeropad.console.data.db

import kotlinx.coroutines.flow.Flow

interface LayoutProfileDao {

    fun observeAll(): Flow<List<LayoutProfileEntity>>

    suspend fun byId(id: Long): LayoutProfileEntity?

    suspend fun upsert(profile: LayoutProfileEntity): Long

    suspend fun update(profile: LayoutProfileEntity)

    suspend fun deleteById(id: Long)

    suspend fun count(): Int

    /** F2 — names only, so seeding can add missing built-in packs. */

    suspend fun allNames(): List<String>
}

interface MacroDao {

    fun observeAll(): Flow<List<MacroEntity>>

    suspend fun byId(id: Long): MacroEntity?

    suspend fun upsert(macro: MacroEntity): Long

    suspend fun delete(macro: MacroEntity)
}

interface GamepadProfileDao {

    fun observeAll(): Flow<List<GamepadProfileEntity>>

    suspend fun byId(id: Long): GamepadProfileEntity?

    suspend fun upsert(profile: GamepadProfileEntity): Long

    suspend fun deleteById(id: Long)

    suspend fun count(): Int
}
