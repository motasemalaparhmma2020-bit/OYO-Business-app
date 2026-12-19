package com.oyoplast.myoyobusinessapp.firebase

import android.content.Context
import android.net.Uri
import com.google.firebase.storage.FirebaseStorage
import kotlinx.coroutines.tasks.await

/**
 * Android-specific Firebase Cloud Storage implementation
 * Handles file uploads (images, documents) to Firebase Storage
 */
class FirebaseStorageServiceAndroid(
    private val context: Context,
    private val userId: String
) {
    
    private val storage = FirebaseStorage.getInstance().reference
    
    companion object {
        private const val TAG = "FirebaseStorageAndroid"
        private const val MAX_FILE_SIZE = 10 * 1024 * 1024L // 10 MB
        private const val PROFILE_IMAGE_FOLDER = "profile-images"
        private const val TRANSACTION_ATTACHMENTS_FOLDER = "transactions"
        private const val LEDGER_BACKUPS_FOLDER = "backups"
    }
    
    /**
     * Upload user profile image
     * @param imageUri URI of the image file
     */
    suspend fun uploadProfileImage(imageUri: Uri): Result<String> = try {
        val file = storage.child(PROFILE_IMAGE_FOLDER).child(userId).child("profile-image.jpg")
        
        // Check file size
        val contentResolver = context.contentResolver
        val cursor = contentResolver.query(imageUri, null, null, null, null)
        val sizeColumn = cursor?.getColumnIndex(android.provider.MediaStore.MediaColumns.SIZE)
        cursor?.moveToFirst()
        val fileSize = sizeColumn?.let { cursor.getLong(it) } ?: 0L
        cursor?.close()
        
        if (fileSize > MAX_FILE_SIZE) {
            return Result.failure(Exception("Image size exceeds ${MAX_FILE_SIZE / 1024 / 1024}MB"))
        }
        
        // Upload file
        file.putFile(imageUri).await()
        
        // Get download URL
        val downloadUrl = file.downloadUrl.await().toString()
        Result.success(downloadUrl)
    } catch (e: Exception) {
        Result.failure(e)
    }
    
    /**
     * Upload transaction attachment
     * @param transactionId ID of the transaction
     * @param fileUri URI of the file to upload
     * @param fileName Name of the file
     */
    suspend fun uploadTransactionAttachment(
        transactionId: String,
        fileUri: Uri,
        fileName: String
    ): Result<String> = try {
        val file = storage.child(TRANSACTION_ATTACHMENTS_FOLDER)
            .child(transactionId)
            .child(fileName)
        
        // Check file size
        val contentResolver = context.contentResolver
        val cursor = contentResolver.query(fileUri, null, null, null, null)
        val sizeColumn = cursor?.getColumnIndex(android.provider.MediaStore.MediaColumns.SIZE)
        cursor?.moveToFirst()
        val fileSize = sizeColumn?.let { cursor.getLong(it) } ?: 0L
        cursor?.close()
        
        if (fileSize > MAX_FILE_SIZE) {
            return Result.failure(Exception("File size exceeds ${MAX_FILE_SIZE / 1024 / 1024}MB"))
        }
        
        // Upload file
        file.putFile(fileUri).await()
        
        // Get download URL
        val downloadUrl = file.downloadUrl.await().toString()
        Result.success(downloadUrl)
    } catch (e: Exception) {
        Result.failure(e)
    }
    
    /**
     * Upload ledger backup
     * @param fileName Name of the backup file
     * @param data Backup data as bytes
     */
    suspend fun uploadLedgerBackup(fileName: String, data: ByteArray): Result<String> = try {
        val file = storage.child(LEDGER_BACKUPS_FOLDER).child(userId).child(fileName)
        
        if (data.size > MAX_FILE_SIZE) {
            return Result.failure(Exception("Backup size exceeds ${MAX_FILE_SIZE / 1024 / 1024}MB"))
        }
        
        // Upload file
        file.putBytes(data).await()
        
        // Get download URL
        val downloadUrl = file.downloadUrl.await().toString()
        Result.success(downloadUrl)
    } catch (e: Exception) {
        Result.failure(e)
    }
    
    /**
     * Download file by URL
     * @param downloadUrl URL of the file to download
     */
    suspend fun downloadFile(downloadUrl: String): Result<ByteArray> = try {
        val file = storage.getReferenceFromUrl(downloadUrl)
        val bytes = file.getBytes(MAX_FILE_SIZE).await()
        Result.success(bytes)
    } catch (e: Exception) {
        Result.failure(e)
    }
    
    /**
     * Delete file
     * @param filePath Path of the file to delete
     */
    suspend fun deleteFile(filePath: String): Result<Unit> = try {
        storage.child(filePath).delete().await()
        Result.success(Unit)
    } catch (e: Exception) {
        Result.failure(e)
    }
    
    /**
     * Get file download URL
     * @param filePath Path of the file
     */
    suspend fun getDownloadUrl(filePath: String): Result<String> = try {
        val url = storage.child(filePath).downloadUrl.await().toString()
        Result.success(url)
    } catch (e: Exception) {
        Result.failure(e)
    }
}
