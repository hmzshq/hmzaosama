package com.example.hamzaosama

import android.content.Context
import android.net.Uri
import android.util.Log
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import javax.crypto.Cipher
import javax.crypto.CipherInputStream
import javax.crypto.CipherOutputStream
import javax.crypto.spec.SecretKeySpec

class TrackingSyncManager(
    private val context: Context,
    private val trackingDao: StudentTrackingDao
) {
    private val AES_KEY = "MySuperSecretKey".toByteArray() // Same key as MainActivity
    private val gson = Gson()
    
    // Data classes for export/import
    data class TrackingExport(
        val exportTimestamp: Long,
        val exportedBy: String,
        val appVersion: String,
        val trackingData: List<StudentTracking>,
        val statistics: ExportStatistics
    )
    
    data class ExportStatistics(
        val totalRecords: Int,
        val recordsWithNotes: Int,
        val verifiedRecords: Int,
        val totalChecks: Int,
        val filesCovered: List<String>
    )
    
    data class ImportResult(
        val success: Boolean,
        val message: String,
        val importedCount: Int,
        val conflictCount: Int,
        val errorCount: Int,
        val details: List<String> = emptyList()
    )
    
    /**
     * Export tracking data to encrypted ZIP file
     */
    suspend fun exportTrackingData(
        userIdentifier: String,
        sourceFiles: List<String>? = null // null = export all
    ): File? {
        return try {
            // Get tracking data to export
            val trackingData = if (sourceFiles != null) {
                sourceFiles.flatMap { trackingDao.getTrackingByFile(it) }
            } else {
                trackingDao.getAllTracking()
            }
            
            if (trackingData.isEmpty()) {
                Log.w("TrackingSync", "No tracking data to export")
                return null
            }
            
            // Create export statistics
            val stats = ExportStatistics(
                totalRecords = trackingData.size,
                recordsWithNotes = trackingData.count { it.notes.isNotEmpty() },
                verifiedRecords = trackingData.count { it.isVerified },
                totalChecks = trackingData.sumOf { it.checkCount },
                filesCovered = trackingData.map { it.sourceFile }.distinct()
            )
            
            // Create export object
            val exportData = TrackingExport(
                exportTimestamp = System.currentTimeMillis(),
                exportedBy = userIdentifier,
                appVersion = "1.0", // You can get this from BuildConfig
                trackingData = trackingData,
                statistics = stats
            )
            
            // Create temp directory for export
            val exportDir = File(context.getExternalFilesDir(null), "tracking_export_${System.currentTimeMillis()}")
            exportDir.mkdirs()
            
            // Write tracking data to JSON
            val jsonFile = File(exportDir, "tracking_data.json")
            jsonFile.writeText(gson.toJson(exportData))
            
            // Create ZIP file
            val zipFile = File(context.getExternalFilesDir(null), "tracking_export_${System.currentTimeMillis()}.zip")
            zipDirectory(exportDir, zipFile)
            
            // Encrypt ZIP file
            val encryptedFile = File(context.getExternalFilesDir(null), "tracking_export_encrypted_${System.currentTimeMillis()}.zip")
            encryptFile(zipFile, encryptedFile)
            
            // Cleanup temp files
            exportDir.deleteRecursively()
            zipFile.delete()
            
            Log.i("TrackingSync", "Successfully exported ${trackingData.size} tracking records")
            encryptedFile
            
        } catch (e: Exception) {
            Log.e("TrackingSync", "Export failed", e)
            null
        }
    }
    
    /**
     * Import and merge tracking data from encrypted ZIP
     */
    suspend fun importTrackingData(
        uri: Uri,
        userIdentifier: String,
        conflictResolution: ConflictResolution = ConflictResolution.MERGE_NEWER
    ): ImportResult {
        return try {
            // Create temp directory
            val tempDir = File(context.getExternalFilesDir(null), "tracking_import_${System.currentTimeMillis()}")
            tempDir.mkdirs()
            
            // Copy encrypted file to temp
            val encryptedFile = File(tempDir, "import_encrypted.zip")
            context.contentResolver.openInputStream(uri)?.use { input ->
                encryptedFile.outputStream().use { output ->
                    input.copyTo(output)
                }
            }
            
            // Decrypt
            val zipFile = File(tempDir, "import.zip")
            decryptFile(encryptedFile, zipFile)
            
            // Unzip
            unzip(zipFile, tempDir)
            
            // Read tracking data
            val jsonFile = File(tempDir, "tracking_data.json")
            if (!jsonFile.exists()) {
                return ImportResult(false, "Invalid import file: tracking_data.json not found", 0, 0, 1)
            }
            
            val exportData: TrackingExport = gson.fromJson(
                jsonFile.readText(),
                object : TypeToken<TrackingExport>() {}.type
            )
            
            // Import data with conflict resolution
            val result = mergeTrackingData(exportData.trackingData, userIdentifier, conflictResolution)
            
            // Cleanup
            tempDir.deleteRecursively()
            
            Log.i("TrackingSync", "Import completed: ${result.importedCount} imported, ${result.conflictCount} conflicts")
            result
            
        } catch (e: Exception) {
            Log.e("TrackingSync", "Import failed", e)
            ImportResult(false, "Import failed: ${e.message}", 0, 0, 1)
        }
    }
    
    /**
     * Merge tracking data with conflict resolution
     */
    private suspend fun mergeTrackingData(
        importData: List<StudentTracking>,
        userIdentifier: String,
        conflictResolution: ConflictResolution
    ): ImportResult {
        var importedCount = 0
        var conflictCount = 0
        var errorCount = 0
        val details = mutableListOf<String>()
        
        for (importTracking in importData) {
            try {
                val existingTracking = trackingDao.getTrackingByIdentifier(
                    importTracking.studentIdentifier,
                    importTracking.sourceFile
                )
                
                if (existingTracking == null) {
                    // New tracking record - just insert
                    trackingDao.insertTracking(
                        importTracking.copy(
                            id = 0, // Let DB generate new ID
                            lastModified = System.currentTimeMillis(),
                            version = 1
                        )
                    )
                    importedCount++
                } else {
                    // Conflict - apply resolution strategy
                    val mergedTracking = when (conflictResolution) {
                        ConflictResolution.OVERWRITE -> {
                            importTracking.copy(
                                id = existingTracking.id,
                                lastModified = System.currentTimeMillis(),
                                version = existingTracking.version + 1
                            )
                        }
                        ConflictResolution.MERGE_NEWER -> {
                            if (importTracking.lastModified > existingTracking.lastModified) {
                                importTracking.copy(
                                    id = existingTracking.id,
                                    version = existingTracking.version + 1
                                )
                            } else {
                                null // Keep existing
                            }
                        }
                        ConflictResolution.MERGE_ADDITIVE -> {
                            existingTracking.copy(
                                checkCount = existingTracking.checkCount + importTracking.checkCount,
                                notes = if (importTracking.notes.isNotEmpty()) {
                                    if (existingTracking.notes.isNotEmpty()) {
                                        "${existingTracking.notes}\\n---\\n${importTracking.notes}"
                                    } else {
                                        importTracking.notes
                                    }
                                } else {
                                    existingTracking.notes
                                },
                                isVerified = existingTracking.isVerified || importTracking.isVerified,
                                lastModified = System.currentTimeMillis(),
                                version = existingTracking.version + 1
                            )
                        }
                        ConflictResolution.SKIP -> null // Keep existing, don't update
                    }
                    
                    if (mergedTracking != null) {
                        trackingDao.updateTracking(mergedTracking)
                        importedCount++
                    }
                    
                    conflictCount++
                    details.add("Conflict resolved for ${importTracking.studentIdentifier} using $conflictResolution")
                }
                
            } catch (e: Exception) {
                errorCount++
                details.add("Error importing ${importTracking.studentIdentifier}: ${e.message}")
                Log.e("TrackingSync", "Error importing tracking record", e)
            }
        }
        
        return ImportResult(
            success = errorCount == 0,
            message = if (errorCount == 0) "Import successful" else "Import completed with errors",
            importedCount = importedCount,
            conflictCount = conflictCount,
            errorCount = errorCount,
            details = details
        )
    }
    
    /**
     * Get tracking statistics for a file
     */
    suspend fun getTrackingStatistics(sourceFile: String): ExportStatistics {
        val trackingData = trackingDao.getTrackingByFile(sourceFile)
        return ExportStatistics(
            totalRecords = trackingData.size,
            recordsWithNotes = trackingData.count { it.notes.isNotEmpty() },
            verifiedRecords = trackingData.count { it.isVerified },
            totalChecks = trackingData.sumOf { it.checkCount },
            filesCovered = listOf(sourceFile)
        )
    }
    
    // Helper functions for encryption and file operations
    private fun encryptFile(inputFile: File, outputFile: File) {
        val keySpec = SecretKeySpec(AES_KEY, "AES")
        val cipher = Cipher.getInstance("AES")
        cipher.init(Cipher.ENCRYPT_MODE, keySpec)
        inputFile.inputStream().use { input ->
            CipherOutputStream(outputFile.outputStream(), cipher).use { output ->
                input.copyTo(output)
            }
        }
    }
    
    private fun decryptFile(inputFile: File, outputFile: File) {
        val keySpec = SecretKeySpec(AES_KEY, "AES")
        val cipher = Cipher.getInstance("AES")
        cipher.init(Cipher.DECRYPT_MODE, keySpec)
        CipherInputStream(inputFile.inputStream(), cipher).use { input ->
            outputFile.outputStream().use { output ->
                input.copyTo(output)
            }
        }
    }
    
    private fun zipDirectory(sourceDir: File, zipFile: File) {
        ZipOutputStream(zipFile.outputStream()).use { zos ->
            sourceDir.walkTopDown().forEach { file ->
                if (file.isFile) {
                    val entryName = file.relativeTo(sourceDir).path
                    zos.putNextEntry(ZipEntry(entryName))
                    file.inputStream().copyTo(zos)
                    zos.closeEntry()
                }
            }
        }
    }
    
    private fun unzip(zipFile: File, targetDir: File) {
        ZipInputStream(zipFile.inputStream()).use { zis ->
            var entry = zis.nextEntry
            while (entry != null) {
                val outFile = File(targetDir, entry.name)
                if (entry.isDirectory) {
                    outFile.mkdirs()
                } else {
                    outFile.parentFile?.mkdirs()
                    outFile.outputStream().use { output ->
                        zis.copyTo(output)
                    }
                }
                zis.closeEntry()
                entry = zis.nextEntry
            }
        }
    }
}

enum class ConflictResolution {
    OVERWRITE,      // Replace existing with imported
    MERGE_NEWER,    // Keep the record with newer timestamp
    MERGE_ADDITIVE, // Add check counts, combine notes
    SKIP           // Keep existing, ignore imported
}
