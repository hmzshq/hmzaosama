package com.example.hamzaosama

import androidx.room.Entity
import androidx.room.PrimaryKey
import androidx.room.ColumnInfo
import java.util.Date

// Data class for individual check events (same as original)
data class CheckEvent(val dateTime: String, val note: String)

@Entity(tableName = "student_tracking")
data class StudentTracking(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    
    // Link to original student data using unique identifier
    @ColumnInfo(name = "student_identifier") val studentIdentifier: String, // Combination of name + studentId + department
    @ColumnInfo(name = "source_file") val sourceFile: String,
    
    // Tracking information
    @ColumnInfo(name = "check_count") val checkCount: Int = 0,
    @ColumnInfo(name = "notes") val notes: String = "", // Latest note for quick access
    @ColumnInfo(name = "check_history") val checkHistory: String = "[]", // JSON array of CheckEvent objects
    @ColumnInfo(name = "is_verified") val isVerified: Boolean = false,
    @ColumnInfo(name = "verification_date") val verificationDate: Long? = null,
    @ColumnInfo(name = "status") val status: String = "pending", // pending, verified, flagged, etc.
    
    // Metadata for synchronization
    @ColumnInfo(name = "last_modified") val lastModified: Long = System.currentTimeMillis(),
    @ColumnInfo(name = "modified_by") val modifiedBy: String = "", // User identifier
    @ColumnInfo(name = "version") val version: Int = 1, // For conflict resolution
    
    // Additional custom fields that can be added by users
    @ColumnInfo(name = "custom_data") val customData: String = "{}" // JSON string for extensible custom fields
) {
    // Companion object for creating unique identifiers
    companion object {
        fun createIdentifier(name: String, studentId: String, department: String): String {
            // Create a consistent identifier that survives Excel file updates
            return "${name.trim().lowercase()}|${studentId.trim()}|${department.trim().lowercase()}"
        }
        
        fun createIdentifierFromStudent(student: StudentData): String {
            // Use database UID + source file name for absolute uniqueness
            // This ensures each database record has its own tracking, even if students have identical info
            return "${student.sourceFileName}|uid_${student.uid}|${student.name.trim()}|${student.studentId.trim()}"
        }
    }
}
