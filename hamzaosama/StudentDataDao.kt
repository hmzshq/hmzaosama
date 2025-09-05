package com.example.hamzaosama

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update

@Dao
interface StudentDataDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(students: List<StudentData>)

    @Query("SELECT * FROM students WHERE name LIKE '%' || :query || '%' OR studentId LIKE '%' || :query || '%' OR department LIKE '%' || :query || '%'")
    suspend fun searchStudents(query: String): List<StudentData>

    // Enhanced search that includes all fields JSON content
    @Query("SELECT * FROM students WHERE name LIKE '%' || :query || '%' OR studentId LIKE '%' || :query || '%' OR department LIKE '%' || :query || '%' OR all_fields LIKE '%' || :query || '%'")
    suspend fun searchStudentsInAllFields(query: String): List<StudentData>
    
    // Search with multiple query terms (AND logic)
    @Query("SELECT * FROM students WHERE all_fields LIKE '%' || :query1 || '%' AND all_fields LIKE '%' || :query2 || '%'")
    suspend fun searchStudentsWithMultipleTerms(query1: String, query2: String): List<StudentData>
    
    // Search with three query terms (AND logic)
    @Query("SELECT * FROM students WHERE all_fields LIKE '%' || :query1 || '%' AND all_fields LIKE '%' || :query2 || '%' AND all_fields LIKE '%' || :query3 || '%'")
    suspend fun searchStudentsWithThreeTerms(query1: String, query2: String, query3: String): List<StudentData>
    
    // Get students by source file (useful for file-specific searches)
    @Query("SELECT * FROM students WHERE sourceFileName = :fileName")
    suspend fun getStudentsByFile(fileName: String): List<StudentData>

    @Query("SELECT * FROM students")
    suspend fun getAll(): List<StudentData>

    @Query("DELETE FROM students WHERE sourceFileName = :fileName")
    suspend fun deleteBySourceFileName(fileName: String)

    @Update
    suspend fun updateStudent(student: StudentData)
}
