package com.serratocreations.phovo.core.database

import com.serratocreations.phovo.core.database.dao.PhovoMediaDao

/**
 * The tables every platform has. Each platform's database implements it alongside its own tables,
 * so common code can reach the shared DAOs without knowing which database it runs on.
 */
interface MediaDatabase {
    fun getPhovoItemDao(): PhovoMediaDao
}
