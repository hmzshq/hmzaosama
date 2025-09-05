package com.example.hamzaosama

import android.content.Intent
import android.graphics.pdf.PdfDocument
import android.os.Bundle
import android.os.Environment
import android.text.InputType
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.FileProvider
import androidx.activity.result.contract.ActivityResultContracts
import org.apache.poi.ss.usermodel.WorkbookFactory
import org.apache.poi.xssf.usermodel.XSSFWorkbook
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import android.Manifest
import android.content.pm.PackageManager
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import android.os.Build
import android.graphics.Typeface
import android.view.Gravity
import android.app.Dialog
import android.graphics.Color
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.launch
import com.google.gson.Gson
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.snackbar.Snackbar
import com.google.android.material.button.MaterialButton
import android.content.res.ColorStateList
import com.example.hamzaosama.CheckedCard
import android.widget.ListView
import android.widget.ArrayAdapter
import android.view.ViewGroup

class StudentIdActivity : AppCompatActivity() {
    private var isEditMode = false
    private lateinit var infoContainer: LinearLayout
    private lateinit var studentFields: HashMap<String, String>
    private lateinit var fileName: String
    private var rowIndex: Int = -1
    private var headers: List<String> = emptyList()
    private var allFields: List<Pair<String, String>> = emptyList()
    private var editTexts: MutableMap<String, EditText> = mutableMapOf()
    private var newImagePath: String? = null
    private var cameraImageUri: android.net.Uri? = null
    private var pendingCameraImagePath: String? = null
    private var isAdmin: Boolean = false
    private lateinit var trackingDao: StudentTrackingDao
    private var currentTracking: StudentTracking? = null

    // Activity Result Launchers
    private val pickImageLauncher = registerForActivityResult(
        ActivityResultContracts.GetContent()
    ) { uri ->
        uri?.let { handleImageSelection(it) }
    }

    private val captureImageLauncher = registerForActivityResult(
        ActivityResultContracts.TakePicture()
    ) { success ->
        if (success) {
            cameraImageUri?.let { handleCameraImage(it) }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_student_id)

        // Request storage permission if needed
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.WRITE_EXTERNAL_STORAGE) != PackageManager.PERMISSION_GRANTED) {
                ActivityCompat.requestPermissions(this, arrayOf(Manifest.permission.WRITE_EXTERNAL_STORAGE), 1234)
            }
        }

        studentFields = intent.getSerializableExtra("studentFields") as? HashMap<String, String> ?: return
        fileName = intent.getStringExtra("fileName") ?: ""
        rowIndex = intent.getIntExtra("rowIndex", -1)
        headers = intent.getStringArrayExtra("headers")?.toList() ?: studentFields.keys.toList()
        allFields = studentFields.entries.map { it.key to it.value }

        val studentName = studentFields["الاسم والنسبة"] ?: studentFields["name"] ?: "اسم غير معروف"
        findViewById<TextView>(R.id.studentName).text = studentName
        infoContainer = findViewById(R.id.infoContainer)
        showFields()

        // Robust image loading with fallback search
        loadStudentImage()

        isAdmin = intent.getBooleanExtra("isAdmin", false)
        
        // Initialize tracking DAO and load tracking data
        val database = StudentDatabase.getDatabase(this)
        trackingDao = database.studentTrackingDao()
        loadTrackingData()
        
        val btnEdit = findViewById<Button>(R.id.btnEdit)
        val btnShare = findViewById<Button>(R.id.btnShare)
        val btnChangePicture = findViewById<Button>(R.id.btnChangePicture)
        if (!isAdmin) {
            btnEdit.visibility = View.GONE
            btnChangePicture.visibility = View.GONE
        }

        btnChangePicture.setOnClickListener {
            val options = arrayOf("التقاط صورة بالكاميرا", "اختيار من المعرض")
            MaterialAlertDialogBuilder(this)
                .setTitle("تغيير الصورة")
                .setItems(options) { _, which ->
                    when (which) {
                        0 -> { // Camera
                            val fileName = "student_img_${System.currentTimeMillis()}.jpg"
                            val file = File(filesDir, fileName)
                            pendingCameraImagePath = file.absolutePath
                            cameraImageUri = androidx.core.content.FileProvider.getUriForFile(
                                this, "$packageName.fileprovider", file)
                            cameraImageUri?.let { uri ->
                                captureImageLauncher.launch(uri)
                            }
                        }
                        1 -> { // Gallery
                            pickImageLauncher.launch("image/*")
                        }
                    }
                }
                .setNegativeButton("إلغاء", null)
                .show()
        }

        btnEdit.setOnClickListener {
            if (!isAdmin) return@setOnClickListener
            if (!isEditMode) {
                isEditMode = true
                btnEdit.text = "حفظ"
                btnChangePicture.visibility = View.VISIBLE
                showFields(editable = true)
            } else {
                // Save changes
                isEditMode = false
                btnEdit.text = "تعديل"
                btnChangePicture.visibility = View.GONE
                // Update studentFields from EditTexts
                for ((key, editText) in editTexts) {
                    studentFields[key] = editText.text.toString()
                }
                // If a new image was picked, update the image path
                newImagePath?.let {
                    studentFields["صورة"] = it
                    val imageView = findViewById<ImageView>(R.id.studentImage)
                    imageView.setImageURI(android.net.Uri.fromFile(java.io.File(it)))
                    newImagePath = null
                }
                showFields()
                // Save to Excel
                saveStudentToExcel()
                // Save to Room database
                val updatedAllFields = HashMap(studentFields)
                val updatedAllFieldsJson = Gson().toJson(updatedAllFields)
                val uid = rowIndex
                val name = studentFields["name"] ?: studentFields["اسم"] ?: studentFields["الاسم"] ?: studentFields["الأسم"] ?: studentFields["الاسم والنسبة"] ?: ""
                val studentId = studentFields["id"] ?: studentFields["studentId"] ?: studentFields["الرقم الجامعي"] ?: ""
                val department = studentFields["department"] ?: studentFields["القسم"] ?: ""
                val imagePath = studentFields["صورة"]
                val fileNameSource = fileName
                val updatedStudent = com.example.hamzaosama.StudentData(
                    uid = uid,
                    name = name,
                    studentId = studentId,
                    department = department,
                    imagePath = imagePath,
                    allFields = updatedAllFieldsJson,
                    sourceFileName = fileNameSource
                )
                lifecycleScope.launch {
                    val db = com.example.hamzaosama.StudentDatabase.getDatabase(this@StudentIdActivity)
                    withContext(Dispatchers.IO) {
                        db.studentDataDao().updateStudent(updatedStudent)
                    }
                    // Reload the student from DB and update UI
                    val reloaded = withContext(Dispatchers.IO) {
                        db.studentDataDao().getAll().find { it.uid == uid }
                    }
                    if (reloaded != null) {
                        runOnUiThread {
                            // Update studentFields and UI
                            val map: HashMap<String, String> = Gson().fromJson(reloaded.allFields, object : com.google.gson.reflect.TypeToken<HashMap<String, String>>() {}.type)
                            studentFields.clear()
                            studentFields.putAll(map)
                            allFields = map.entries.map { it.key to it.value }
                            showFields()
                            loadStudentImage()
                            Snackbar.make(findViewById(android.R.id.content), "تم حفظ التعديلات بنجاح", Snackbar.LENGTH_SHORT).show()
                        }
                    } else {
                        runOnUiThread {
                            Snackbar.make(findViewById(android.R.id.content), "حدث خطأ أثناء التحديث!", Snackbar.LENGTH_LONG).show()
                        }
                    }
                }
                // Return updated data to MainActivity
                val resultIntent = Intent()
                resultIntent.putExtra("updatedFields", HashMap(studentFields))
                resultIntent.putExtra("rowIndex", rowIndex)
                resultIntent.putExtra("fileName", fileName)
                setResult(RESULT_OK, resultIntent)
            }
        }

        btnShare.setOnClickListener {
            shareCardAsPdf()
        }

        findViewById<TextView>(R.id.fileNameText).text = if (fileName.isNotEmpty()) "مصدر الملف: $fileName" else ""

        val studentImage = findViewById<ImageView>(R.id.studentImage)
        studentImage.setOnClickListener {
            val dialog = Dialog(this, android.R.style.Theme_Black_NoTitleBar_Fullscreen)
            val imageView = ImageView(this)
            imageView.setImageDrawable(studentImage.drawable)
            imageView.scaleType = ImageView.ScaleType.FIT_CENTER
            imageView.setBackgroundColor(Color.BLACK)
            imageView.setOnClickListener { dialog.dismiss() }
            dialog.setContentView(imageView)
            dialog.show()
        }

        val btnCheckCount = findViewById<Button>(R.id.btnCheckCount)
        val btnShowStudentHistory = findViewById<Button>(R.id.btnShowStudentHistory)
        
        updateTrackingUI()
        
        // Restore original behavior: green button shows dialog for note AND increments count
        btnCheckCount.setOnClickListener {
            val input = EditText(this)
            input.hint = "اكتب ملاحظة (اختياري)"
            input.setText(currentTracking?.notes ?: "")
            MaterialAlertDialogBuilder(this)
                .setTitle("إضافة تحقق جديد")
                .setView(input)
                .setPositiveButton("حفظ") { _, _ ->
                    val note = input.text.toString()
                    lifecycleScope.launch {
                        // Increment count AND save note in one action
                        incrementCheckCountWithNote(note)
                    }
                }
                .setNegativeButton("إلغاء", null)
                .show()
        }
        btnShowStudentHistory.setOnClickListener {
            showTrackingHistory()
        }
    }

    override fun onResume() {
        super.onResume()
        // Refresh the image when activity resumes to show any updates
        loadStudentImage()
        // Refresh tracking data
        loadTrackingData()
    }
    
    // --- Tracking Methods ---
    
    private fun updateTrackingUI() {
        val tracking = currentTracking ?: return
        val btnCheckCount = findViewById<Button>(R.id.btnCheckCount)
        btnCheckCount.text = "تم التحقق ${tracking.checkCount} مرة"
    }
    
    private fun loadTrackingData() {
        lifecycleScope.launch {
            try {
                val studentData = getStudentDataFromFields()
                val identifier = StudentTracking.createIdentifierFromStudent(studentData)
                currentTracking = trackingDao.getTrackingByIdentifier(identifier, fileName)
                
                if (currentTracking == null) {
                    // Create initial tracking record
                    val newTracking = StudentTracking(
                        studentIdentifier = identifier,
                        sourceFile = fileName,
                        checkCount = 0,
                        notes = "",
                        isVerified = false,
                        status = "pending",
                        modifiedBy = if (isAdmin) "admin" else "user"
                    )
                    trackingDao.insertTracking(newTracking)
                    currentTracking = trackingDao.getTrackingByIdentifier(identifier, fileName)
                }
                
                runOnUiThread {
                    updateTrackingUI()
                }
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
    }
    
    private suspend fun incrementCheckCountWithNote(note: String) {
        try {
            val current = currentTracking ?: return
            
            // Create new check event
            val now = java.time.LocalDateTime.now().toString()
            val newCheckEvent = CheckEvent(now, note)
            
            // Get existing history
            val existingHistory: MutableList<CheckEvent> = try {
                if (current.checkHistory.isNotEmpty() && current.checkHistory != "[]") {
                    Gson().fromJson(current.checkHistory, Array<CheckEvent>::class.java).toMutableList()
                } else {
                    mutableListOf()
                }
            } catch (e: Exception) {
                mutableListOf()
            }
            
            // Add new event to history
            existingHistory.add(newCheckEvent)
            
            // Update tracking record
            val updated = current.copy(
                checkCount = current.checkCount + 1,
                notes = note, // Keep latest note for quick access
                checkHistory = Gson().toJson(existingHistory), // Store full history
                lastModified = System.currentTimeMillis(),
                version = current.version + 1
            )
            
            trackingDao.updateTracking(updated)
            currentTracking = updated
            
            runOnUiThread {
                updateTrackingUI()
                val message = if (note.isNotEmpty()) {
                    "تم زيادة عداد الفحص إلى ${updated.checkCount} وحفظ الملاحظة"
                } else {
                    "تم زيادة عداد الفحص إلى ${updated.checkCount}"
                }
                Snackbar.make(
                    findViewById(android.R.id.content),
                    message,
                    Snackbar.LENGTH_SHORT
                ).show()
            }
        } catch (e: Exception) {
            e.printStackTrace()
            runOnUiThread {
                Snackbar.make(
                    findViewById(android.R.id.content),
                    "حدث خطأ في تحديث العداد",
                    Snackbar.LENGTH_LONG
                ).show()
            }
        }
    }
    
    
    private fun showTrackingHistory() {
        val current = currentTracking ?: run {
            MaterialAlertDialogBuilder(this)
                .setTitle("سجل الشخص")
                .setMessage("لا يوجد سجل سابق")
                .setPositiveButton("حسناً", null)
                .show()
            return
        }
        
        // Get the complete history
        val historyList: List<CheckEvent> = try {
            if (current.checkHistory.isNotEmpty() && current.checkHistory != "[]") {
                Gson().fromJson(current.checkHistory, Array<CheckEvent>::class.java).toList()
            } else {
                emptyList()
            }
        } catch (e: Exception) {
            emptyList()
        }
        
        if (historyList.isEmpty()) {
            MaterialAlertDialogBuilder(this)
                .setTitle("سجل الشخص")
                .setMessage("لا يوجد سجل سابق")
                .setPositiveButton("حسناً", null)
                .show()
        } else {
            // Create the same ListView display as the original system
            val inflater = layoutInflater
            val adapter = object : ArrayAdapter<CheckEvent>(this, R.layout.history_item, historyList) {
                override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
                    val view = convertView ?: inflater.inflate(R.layout.history_item, parent, false)
                    val event = getItem(position)
                    val dateView = view.findViewById<TextView>(R.id.historyDateTime)
                    dateView.text = event?.dateTime?.let { formatDateToArabic(it) } ?: ""
                    val noteView = view.findViewById<TextView>(R.id.historyNote)
                    noteView.text = if (event?.note.isNullOrEmpty()) "بدون ملاحظة" else event?.note
                    return view
                }
            }
            
            val listView = ListView(this)
            listView.adapter = adapter
            val container = LinearLayout(this)
            container.orientation = LinearLayout.VERTICAL
            val params = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
            val padding = resources.getDimensionPixelSize(R.dimen.activity_horizontal_margin)
            container.setPadding(padding, padding, padding, padding)
            container.addView(listView, params)
            
            val dialog = MaterialAlertDialogBuilder(this)
                .setTitle("سجل الشخص (${historyList.size} مرة)")
                .setView(container)
                .setNegativeButton("إغلاق", null)
                .create()
            
            dialog.setOnShowListener {
                val metrics = resources.displayMetrics
                dialog.window?.setLayout((metrics.widthPixels * 0.95).toInt(), (metrics.heightPixels * 0.7).toInt())
            }
            dialog.show()
        }
    }
    
    private fun getStudentDataFromFields(): StudentData {
        val name = studentFields["name"] ?: studentFields["اسم"] ?: studentFields["الاسم"] ?: studentFields["الأسم"] ?: studentFields["الاسم والنسبة"] ?: ""
        val studentId = studentFields["id"] ?: studentFields["studentId"] ?: studentFields["الرقم الجامعي"] ?: ""
        val department = studentFields["department"] ?: studentFields["القسم"] ?: ""
        val imagePath = studentFields["صورة"]
        
        return StudentData(
            uid = rowIndex,
            name = name,
            studentId = studentId,
            department = department,
            imagePath = imagePath,
            allFields = Gson().toJson(studentFields),
            sourceFileName = fileName
        )
    }
    
    private fun formatTimestamp(timestamp: Long): String {
        return try {
            val date = java.util.Date(timestamp)
            val formatter = java.text.SimpleDateFormat("dd/MM/yyyy HH:mm", java.util.Locale.getDefault())
            formatter.format(date)
        } catch (e: Exception) {
            "غير معروف"
        }
    }

    /**
     * Robust image loading that searches for images in multiple possible locations
     */
    private fun loadStudentImage() {
        val imageView = findViewById<ImageView>(R.id.studentImage)
        val imagePath = studentFields["صورة"] ?: studentFields["picture"]
        
        if (!imagePath.isNullOrEmpty()) {
            // First try the exact path
            val imgFile = File(imagePath)
            if (imgFile.exists()) {
                imageView.setImageURI(android.net.Uri.fromFile(imgFile))
                return
            }
            
            // If exact path doesn't work, search for the image in common locations
            val foundImagePath = findImageInCommonLocations(imagePath)
            if (foundImagePath != null) {
                imageView.setImageURI(android.net.Uri.fromFile(File(foundImagePath)))
                // Update the path in studentFields for future use
                studentFields["صورة"] = foundImagePath
                return
            }
        }
        
        // Try to find image from SharedPreferences for this specific student
        val prefs = getSharedPreferences("imported_files", MODE_PRIVATE)
        val savedImagePath = prefs.getString("image_path_${fileName}_$rowIndex", null)
        if (savedImagePath != null) {
            val savedFile = File(savedImagePath)
            if (savedFile.exists()) {
                imageView.setImageURI(android.net.Uri.fromFile(savedFile))
                // Update the path in studentFields
                studentFields["صورة"] = savedImagePath
                return
            }
        }
        
        // If no image found, show default
        imageView.setImageResource(R.drawable.ic_launcher_foreground)
    }

    /**
     * Search for images in common locations where they might be stored
     */
    private fun findImageInCommonLocations(originalPath: String): String? {
        val fileName = File(originalPath).name
        
        // Search in app's private files directory
        val appFilesDir = filesDir
        val appFile = File(appFilesDir, fileName)
        if (appFile.exists()) return appFile.absolutePath
        
        // Search in external files directory
        val externalFilesDir = getExternalFilesDir(null)
        if (externalFilesDir != null) {
            val externalFile = File(externalFilesDir, fileName)
            if (externalFile.exists()) return externalFile.absolutePath
        }
        
        // Search in public Pictures directory
        val picturesDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES)
        val picturesFile = File(picturesDir, fileName)
        if (picturesFile.exists()) return picturesFile.absolutePath
        
        // Search in Downloads directory
        val downloadsDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
        val downloadsFile = File(downloadsDir, fileName)
        if (downloadsFile.exists()) return downloadsFile.absolutePath
        
        // Search for files with similar names (in case timestamp changed)
        val baseName = fileName.substringBeforeLast("_")
        val extension = fileName.substringAfterLast(".", "")
        
        // Search in Pictures directory for similar names
        if (picturesDir.exists()) {
            picturesDir.listFiles()?.forEach { file ->
                if (file.name.startsWith(baseName) && file.name.endsWith(".$extension")) {
                    return file.absolutePath
                }
            }
        }
        
        // Check SharedPreferences for saved image paths
        val prefs = getSharedPreferences("imported_files", MODE_PRIVATE)
        val allKeys = prefs.all.keys
        for (key in allKeys) {
            if (key.startsWith("image_path_") && key.contains(fileName)) {
                val savedPath = prefs.getString(key, null)
                if (savedPath != null) {
                    val savedFile = File(savedPath)
                    if (savedFile.exists()) {
                        return savedPath
                    }
                }
            }
        }
        
        return null
    }

    private fun toArabicMonth(value: String): String {
        val monthMap = mapOf(
            "january" to "كانون الثاني", "jan" to "كانون الثاني", "01" to "كانون الثاني", "1" to "كانون الثاني",
            "february" to "شباط", "feb" to "شباط", "02" to "شباط", "2" to "شباط",
            "march" to "آذار", "mar" to "آذار", "03" to "آذار", "3" to "آذار",
            "april" to "نيسان", "apr" to "نيسان", "04" to "نيسان", "4" to "نيسان",
            "may" to "أيار", "05" to "أيار", "5" to "أيار",
            "june" to "حزيران", "jun" to "حزيران", "06" to "حزيران", "6" to "حزيران",
            "july" to "تموز", "jul" to "تموز", "07" to "تموز", "7" to "تموز",
            "august" to "آب", "aug" to "آب", "08" to "آب", "8" to "آب",
            "september" to "أيلول", "sep" to "أيلول", "09" to "أيلول", "9" to "أيلول",
            "october" to "تشرين الأول", "oct" to "تشرين الأول", "10" to "تشرين الأول",
            "november" to "تشرين الثاني", "nov" to "تشرين الثاني", "11" to "تشرين الثاني",
            "december" to "كانون الأول", "dec" to "كانون الأول", "12" to "كانون الأول"
        )
        val arabicMonths = listOf(
            "كانون الثاني", "شباط", "آذار", "نيسان", "أيار", "حزيران", "تموز", "آب",
            "أيلول", "تشرين الأول", "تشرين الثاني", "كانون الأول"
        )
        if (arabicMonths.any { value.contains(it) }) return value
        for ((en, ar) in monthMap) {
            val regex = Regex("\\b$en\\b", RegexOption.IGNORE_CASE)
            if (regex.containsMatchIn(value)) {
                return regex.replaceFirst(value, ar)
            }
        }
        return value
    }

    private fun showFields(editable: Boolean = false) {
        infoContainer.removeAllViews()
        editTexts.clear()
        for ((key, value) in allFields) {
            if (key == "صورة" || key.equals("picture", true)) continue
            val row = LinearLayout(this)
            row.orientation = LinearLayout.HORIZONTAL
            row.layoutDirection = View.LAYOUT_DIRECTION_RTL
            row.textDirection = View.TEXT_DIRECTION_RTL
            row.gravity = Gravity.RIGHT or Gravity.CENTER_VERTICAL

            val keyView = TextView(this)
            keyView.text = key
            keyView.setPadding(16, 8, 16, 8)
            keyView.setTypeface(null, Typeface.BOLD)
            keyView.setTextColor(resources.getColor(android.R.color.holo_blue_dark, null))
            keyView.textDirection = View.TEXT_DIRECTION_RTL
            keyView.gravity = Gravity.RIGHT or Gravity.CENTER_VERTICAL

            val displayValue = toArabicMonth(value)
            val valueView = if (editable) {
                val editText = EditText(this)
                editText.setText(displayValue)
                editTexts[key] = editText
                editText.textDirection = View.TEXT_DIRECTION_RTL
                editText.gravity = Gravity.RIGHT or Gravity.CENTER_VERTICAL
                editText
            } else {
                val textView = TextView(this)
                textView.text = displayValue
                textView.setTextColor(resources.getColor(android.R.color.black, null))
                textView.textDirection = View.TEXT_DIRECTION_RTL
                textView.gravity = Gravity.RIGHT or Gravity.CENTER_VERTICAL
                textView
            }
            valueView.setPadding(16, 8, 16, 8)

            row.addView(keyView)
            row.addView(valueView)
            infoContainer.addView(row)
        }
    }

    private fun saveStudentToExcel() {
        if (fileName.isEmpty() || rowIndex < 0) return
        try {
            val file = File(filesDir, fileName)
            val inputStream = FileInputStream(file)
            val workbook = WorkbookFactory.create(inputStream) as XSSFWorkbook
            val sheet = workbook.getSheetAt(0)
            val headerRowIndex = (applicationContext.getSharedPreferences("imported_files", MODE_PRIVATE)
                .getInt("header_row_$fileName", 0))
            val headerRow = sheet.getRow(headerRowIndex)
            val headers = mutableListOf<String>()
            for (cell in headerRow) {
                headers.add(cell.toString())
            }
            val row = sheet.getRow(rowIndex)
            if (row != null) {
                for ((i, header) in headers.withIndex()) {
                    val value = studentFields[header] ?: ""
                    val cell = row.getCell(i) ?: row.createCell(i)
                    cell.setCellValue(value)
                }
            }
            inputStream.close()
            val outputStream = FileOutputStream(file)
            workbook.write(outputStream)
            outputStream.close()
            workbook.close()
            
            // Save image path to SharedPreferences if it was updated
            val imagePath = studentFields["صورة"]
            if (!imagePath.isNullOrEmpty()) {
                val prefs = getSharedPreferences("imported_files", MODE_PRIVATE)
                prefs.edit().putString("image_path_${fileName}_$rowIndex", imagePath).apply()
            }
            
            Snackbar.make(findViewById(android.R.id.content), "تم حفظ التعديلات", Snackbar.LENGTH_SHORT).show()
        } catch (e: Exception) {
            e.printStackTrace()
            Snackbar.make(findViewById(android.R.id.content), "حدث خطأ أثناء حفظ التعديلات", Snackbar.LENGTH_LONG).show()
        }
    }

    private fun shareCardAsPdf() {
        val cardRoot = findViewById<LinearLayout>(R.id.cardRoot)
        // Ensure the view is measured and laid out
        cardRoot.measure(
            View.MeasureSpec.makeMeasureSpec(cardRoot.width, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED)
        )
        cardRoot.layout(0, 0, cardRoot.measuredWidth, cardRoot.measuredHeight)

        val document = PdfDocument()
        val pageInfo = PdfDocument.PageInfo.Builder(cardRoot.width, cardRoot.height, 1).create()
        val page = document.startPage(pageInfo)
        cardRoot.draw(page.canvas)
        document.finishPage(page)
        val pdfFile = File(getExternalFilesDir(Environment.DIRECTORY_DOCUMENTS), "student_card_${System.currentTimeMillis()}.pdf")
        FileOutputStream(pdfFile).use { document.writeTo(it) }
        document.close()
        // Share the PDF
        val uri = FileProvider.getUriForFile(this, "$packageName.fileprovider", pdfFile)
        val intent = Intent(Intent.ACTION_SEND)
        intent.type = "application/pdf"
        intent.putExtra(Intent.EXTRA_STREAM, uri)
        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        try {
            startActivity(Intent.createChooser(intent, "مشاركة البطاقة"))
        } catch (e: Exception) {
            Snackbar.make(findViewById(android.R.id.content), "لا يوجد تطبيق لمشاركة أو عرض ملفات PDF", Snackbar.LENGTH_LONG).show()
        }
    }

    private fun handleImageSelection(uri: android.net.Uri) {
        try {
            // Copy the image to public pictures folder and update the image view
            val inputStream = contentResolver.openInputStream(uri)
            val fileName = "student_img_${System.currentTimeMillis()}.jpg"
            val picturesDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES)
            if (!picturesDir.exists()) picturesDir.mkdirs()
            val file = java.io.File(picturesDir, fileName)
            val outputStream = java.io.FileOutputStream(file)
            inputStream?.copyTo(outputStream)
            inputStream?.close()
            outputStream.close()
            newImagePath = file.absolutePath
            val imageView = findViewById<ImageView>(R.id.studentImage)
            imageView.setImageURI(android.net.Uri.fromFile(file))
            // Update studentFields immediately
            studentFields["صورة"] = file.absolutePath
        } catch (e: Exception) {
            e.printStackTrace()
            Snackbar.make(findViewById(android.R.id.content), "حدث خطأ أثناء حفظ الصورة", Snackbar.LENGTH_LONG).show()
        }
    }

    private fun handleCameraImage(uri: android.net.Uri) {
        try {
            val imagePath = pendingCameraImagePath
            if (imagePath == null) {
                Snackbar.make(findViewById(android.R.id.content), "لم يتم العثور على الصورة الملتقطة", Snackbar.LENGTH_LONG).show()
                return
            }
            val srcFile = java.io.File(imagePath)
            if (!srcFile.exists()) {
                Snackbar.make(findViewById(android.R.id.content), "لم يتم العثور على الصورة الملتقطة", Snackbar.LENGTH_LONG).show()
                return
            }
            val fileName = "student_img_${System.currentTimeMillis()}.jpg"
            val picturesDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES)
            if (!picturesDir.exists()) picturesDir.mkdirs()
            val destFile = java.io.File(picturesDir, fileName)
            srcFile.copyTo(destFile, overwrite = true)
            srcFile.delete()
            newImagePath = destFile.absolutePath
            studentFields["صورة"] = destFile.absolutePath
            val imageView = findViewById<ImageView>(R.id.studentImage)
            imageView.setImageURI(android.net.Uri.fromFile(destFile))
            Snackbar.make(findViewById(android.R.id.content), "تم حفظ الصورة من الكاميرا بنجاح", Snackbar.LENGTH_SHORT).show()
            pendingCameraImagePath = null
        } catch (e: Exception) {
            e.printStackTrace()
            Snackbar.make(findViewById(android.R.id.content), "حدث خطأ أثناء حفظ الصورة من الكاميرا", Snackbar.LENGTH_LONG).show()
        }
    }

    private fun formatDateToArabic(isoString: String): String {
        try {
            val locale = java.util.Locale("ar")
            val input = java.time.LocalDateTime.parse(isoString.substring(0,19))
            val months = listOf(
                "كانون الثاني", "شباط", "آذار", "نيسان", "أيار", "حزيران",
                "تموز", "آب", "أيلول", "تشرين الأول", "تشرين الثاني", "كانون الأول"
            )
            val day = input.dayOfMonth
            val month = months[input.monthValue-1]
            val year = input.year
            val hour = input.hour
            val minute = input.minute
            val ampm = if (hour < 12) "صباحاً" else "مساءً"
            val hour12 = if (hour == 0 || hour == 12) 12 else hour % 12
            // Convert numbers to Arabic
            fun toArabicNum(num: Int): String = num.toString().map {
                when (it) {
                    '0' -> '٠'; '1' -> '١'; '2' -> '٢'; '3' -> '٣'; '4' -> '٤';
                    '5' -> '٥'; '6' -> '٦'; '7' -> '٧'; '8' -> '٨'; '9' -> '٩';
                    else -> it
                }
            }.joinToString("")
            return "${toArabicNum(day)} $month ${toArabicNum(year)} - ${toArabicNum(hour12)}:${toArabicNum(minute).padStart(2,'٠')} $ampm"
        } catch (e: Exception) {
            return isoString
        }
    }
} 