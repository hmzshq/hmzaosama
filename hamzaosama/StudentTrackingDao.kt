package com.example.hamzaosama

import androidx.room.*
import kotlinx.coroutines.flow.Flow

@Dao
interface StudentTrackingDao {
    
    // Basic CRUD operations
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTracking(tracking: StudentTracking): Long
    
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAllTracking(trackingList: List<StudentTracking>)
    
    @Update
    suspend fun updateTracking(tracking: StudentTracking)
    
    @Delete
    suspend fun deleteTracking(tracking: StudentTracking)
    
    // Query operations
    @Query("SELECT * FROM student_tracking WHERE student_identifier = :identifier AND source_file = :sourceFile")
    suspend fun getTrackingByIdentifier(identifier: String, sourceFile: String): StudentTracking?
    
    @Query("SELECT * FROM student_tracking WHERE source_file = :sourceFile")
    suspend fun getTrackingByFile(sourceFile: String): List<StudentTracking>
    
    @Query("SELECT * FROM student_tracking")
    suspend fun getAllTracking(): List<StudentTracking>
    
    @Query("SELECT * FROM student_tracking WHERE notes != ''")
    suspend fun getTrackingWithNotes(): List<StudentTracking>
    
    @Query("SELECT * FROM student_tracking WHERE check_count > 0")
    suspend fun getCheckedTracking(): List<StudentTracking>
    
    @Query("SELECT * FROM student_tracking WHERE is_verified = 1")
    suspend fun getVerifiedTracking(): List<StudentTracking>
    
    @Query("SELECT * FROM student_tracking WHERE status = :status")
    suspend fun getTrackingByStatus(status: String): List<StudentTracking>
    
    // Update specific fields
    @Query("UPDATE student_tracking SET check_count = check_count + 1, last_modified = :timestamp WHERE student_identifier = :identifier AND source_file = :sourceFile")
    suspend fun incrementCheckCount(identifier: String, sourceFile: String, timestamp: Long = System.currentTimeMillis())
    
    @Query("UPDATE student_tracking SET notes = :notes, last_modified = :timestamp WHERE student_identifier = :identifier AND source_file = :sourceFile")
    suspend fun updateNotes(identifier: String, sourceFile: String, notes: String, timestamp: Long = System.currentTimeMillis())
    
    @Query("UPDATE student_tracking SET is_verified = :isVerified, verification_date = :verificationDate, last_modified = :timestamp WHERE student_identifier = :identifier AND source_file = :sourceFile")
    suspend fun updateVerificationStatus(identifier: String, sourceFile: String, isVerified: Boolean, verificationDate: Long?, timestamp: Long = System.currentTimeMillis())
    
    @Query("UPDATE student_tracking SET status = :status, last_modified = :timestamp WHERE student_identifier = :identifier AND source_file = :sourceFile")
    suspend fun updateStatus(identifier: String, sourceFile: String, status: String, timestamp: Long = System.currentTimeMillis())
    
    // Search operations
    @Query("SELECT * FROM student_tracking WHERE notes LIKE '%' || :query || '%' OR status LIKE '%' || :query || '%'")
    suspend fun searchTracking(query: String): List<StudentTracking>
    
    // Synchronization operations
    @Query("SELECT * FROM student_tracking WHERE last_modified >= :timestamp")
    suspend fun getTrackingModifiedSince(timestamp: Long): List<StudentTracking>
    
    @Query("SELECT * FROM student_tracking WHERE version > :version")
    suspend fun getTrackingWithVersionGreaterThan(version: Int): List<StudentTracking>
    
    // Statistics
    @Query("SELECT COUNT(*) FROM student_tracking WHERE source_file = :sourceFile")
    suspend fun getTrackingCountByFile(sourceFile: String): Int
    
    @Query("SELECT COUNT(*) FROM student_tracking WHERE source_file = :sourceFile AND check_count > 0")
    suspend fun getCheckedCountByFile(sourceFile: String): Int
    
    @Query("SELECT COUNT(*) FROM student_tracking WHERE source_file = :sourceFile AND is_verified = 1")
    suspend fun getVerifiedCountByFile(sourceFile: String): Int
    
    @Query("SELECT SUM(check_count) FROM student_tracking WHERE source_file = :sourceFile")
    suspend fun getTotalCheckCountByFile(sourceFile: String): Int
    
    // Cleanup operations
    @Query("DELETE FROM student_tracking WHERE source_file = :sourceFile")
    suspend fun deleteTrackingByFile(sourceFile: String)
    
    @Query("DELETE FROM student_tracking WHERE student_identifier NOT IN (SELECT DISTINCT (name || '|' || studentId || '|' || department) FROM students WHERE sourceFileName = :sourceFile)")
    suspend fun deleteOrphanedTracking(sourceFile: String)
    
    // Note: Complex JOIN queries removed to avoid Room mapping issues
    // Use separate queries in the service layer to get tracking + student data
}
