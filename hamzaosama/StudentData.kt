package com.example.hamzaosama

import androidx.room.Entity
import androidx.room.PrimaryKey
import androidx.room.ColumnInfo

@Entity(tableName = "students")
data class StudentData(
    @PrimaryKey(autoGenerate = true) val uid: Int,
    val name: String,
    val studentId: String,
    val department: String,
    val imagePath: String? = null,
    @ColumnInfo(name = "all_fields") val allFields: String, // JSON string
    val sourceFileName: String // New property to track file origin
) 