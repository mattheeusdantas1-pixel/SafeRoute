package com.example.saferoute.db.local

import androidx.room.Database
import androidx.room.RoomDatabase

// Descreve o banco do Room: quais tabelas existem e quais DAOs dão acesso a elas.
// version = 1 é a primeira versão do banco. exportSchema = false não gera o arquivo de
// esquema, que o projeto não usa.
@Database(entities = [LocalContato::class, LocalTrajeto::class], version = 1, exportSchema = false)
abstract class LocalRoomDatabase : RoomDatabase() {
    abstract fun localContatoDao(): LocalContatoDAO
    abstract fun localTrajetoDao(): LocalTrajetoDAO
}
