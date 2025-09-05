package com.example.hamzaosama

import android.annotation.SuppressLint
import android.app.AlertDialog
import android.content.Context
import android.content.Intent
import android.graphics.Typeface
import android.net.Uri
import android.os.Bundle
import android.os.Environment
import android.provider.OpenableColumns
import android.view.Gravity
import android.view.View
import android.widget.*
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.activity.result.contract.ActivityResultContracts
import org.apache.poi.ss.usermodel.WorkbookFactory
import org.apache.poi.xssf.usermodel.XSSFWorkbook
import org.apache.poi.ss.usermodel.ClientAnchor
import org.apache.poi.xssf.usermodel.XSSFPicture
import org.apache.poi.xssf.usermodel.XSSFSheet
import org.apache.poi.xssf.usermodel.XSSFDrawing
import java.io.*
import java.util.*
import android.util.Log
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.launch
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import android.content.SharedPreferences
import androidx.core.content.FileProvider
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.snackbar.Snackbar
import javax.crypto.Cipher
import javax.crypto.CipherInputStream
import javax.crypto.CipherOutputStream
import javax.crypto.spec.SecretKeySpec
import android.view.ViewGroup
import android.view.LayoutInflater

// Data class for student search matches
data class StudentMatch(val fileName: String, val rowIndex: Int, val student: StudentData)

class FileListAdapter(context: android.content.Context, private val files: List<String>) : ArrayAdapter<String>(context, 0, files) {
    override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
        val view = convertView ?: LayoutInflater.from(context).inflate(android.R.layout.simple_list_item_1, parent, false)
        val textView = view.findViewById<TextView>(android.R.id.text1)
        textView.text = files[position]
        textView.setCompoundDrawablesWithIntrinsicBounds(R.drawable.ic_imported_file, 0, 0, 0)
        textView.compoundDrawablePadding = 16
        return view
    }
}

class MainActivity : AppCompatActivity() {
    private lateinit var btnAdd: Button
    private lateinit var listViewFiles: ListView
    private val fileNames by lazy { loadFileNames() }
    private val fileData = mutableMapOf<String, List<StudentData>>()
    private lateinit var adapter: FileListAdapter
    private var exportFileName: String? = null
    private lateinit var studentDb: StudentDatabase
    private lateinit var studentDao: StudentDataDao
    private lateinit var trackingDao: StudentTrackingDao
    private lateinit var trackingSyncManager: TrackingSyncManager
    private var isAdmin: Boolean = false
    private val AES_KEY = "MySuperSecretKey".toByteArray() // 16 bytes for AES-128
    private val PERMISSIONS_REQUEST_CODE = 1001
    private val REQUIRED_PERMISSIONS = if (android.os.Build.VERSION.SDK_INT >= 33) {
        arrayOf(
            android.Manifest.permission.READ_MEDIA_IMAGES,
            android.Manifest.permission.READ_MEDIA_VIDEO,
            android.Manifest.permission.CAMERA
        )
    } else {
        arrayOf(
            android.Manifest.permission.READ_EXTERNAL_STORAGE,
            android.Manifest.permission.CAMERA
        )
    }
    private val CAMERA_PERMISSION = android.Manifest.permission.CAMERA
    private val STORAGE_REQUEST_CODE = 1001
    private val CAMERA_REQUEST_CODE = 1002

    // Activity Result Launchers
    private val pickExcelFileLauncher = registerForActivityResult(
        ActivityResultContracts.GetContent()
    ) { uri ->
        uri?.let { askHeaderRow(it) }
    }

    private val exportFileLauncher = registerForActivityResult(
        ActivityResultContracts.CreateDocument("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet")
    ) { uri ->
        if (uri != null && exportFileName != null) {
            try {
                val srcFile = File(filesDir, exportFileName!!)
                val outputStream = contentResolver.openOutputStream(uri)
                srcFile.inputStream().use { input ->
                    outputStream?.use { output -> input.copyTo(output) }
                }
                Snackbar.make(findViewById(android.R.id.content),
                    getString(R.string.File_Export_Success), Snackbar.LENGTH_LONG).show()
            } catch (e: Exception) {
                e.printStackTrace()
                Snackbar.make(findViewById(android.R.id.content),
                    getString(R.string.Error_While_Exporting), Snackbar.LENGTH_LONG).show()
            }
        }
        exportFileName = null
    }

    private val studentEditLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == RESULT_OK && result.data != null) {
            val updatedFields = result.data?.getSerializableExtra("updatedFields") as? HashMap<String, String>
            val rowIndex = result.data?.getIntExtra("rowIndex", -1) ?: -1
            val fileName = result.data?.getStringExtra("fileName") ?: return@registerForActivityResult
            Log.d("EditDebug", "Updating file: $fileName at rowIndex: $rowIndex with fields: $updatedFields")
            if (updatedFields != null && rowIndex >= 0) {
                // Clear the in-memory data to force fresh load from Excel file
                fileData.remove(fileName)
                Log.d("EditDebug", "Cleared in-memory data for $fileName to force fresh load.")
            } else {
                Log.e("EditDebug", "updatedFields is null or rowIndex < 0")
            }
        }
    }

    private val importZipLauncher = registerForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.GetContent()
    ) { uri ->
        uri?.let { importDataFromZip(it) }
    }
    
    private val importTrackingLauncher = registerForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.GetContent()
    ) { uri ->
        uri?.let { importTrackingData(it) }
    }
    
    private val exportTrackingLauncher = registerForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.CreateDocument("application/zip")
    ) { uri ->
        if (uri != null) {
            exportTrackingToUri(uri)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)
        // No permission checks or requests
        // Continue app setup as before
        // Check mode
        val prefs = getSharedPreferences("app_mode", MODE_PRIVATE)
        isAdmin = prefs.getBoolean("isAdmin", false)
        if (!prefs.contains("isAdmin")) {
            showRoleSelectionDialog(prefs)
        } else {
            setupUiForMode()
        }

        btnAdd = findViewById(R.id.btnAdd)
        listViewFiles = findViewById(R.id.listViewFiles)
        adapter = FileListAdapter(this, fileNames)
        listViewFiles.adapter = adapter

        btnAdd.setOnClickListener { pickExcelFileLauncher.launch("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet") }

        // Export, share, and delete via long-press
        listViewFiles.setOnItemLongClickListener { _, _, position, _ ->
            val fileName = fileNames[position]
            val options = if (isAdmin) {
                arrayOf(getString(R.string.Delete),
                    getString(R.string.Share), "تصدير البيانات", "تصدير التتبع", "إحصائيات التتبع")
            } else {
                arrayOf("حذف", "إحصائيات التتبع")
            }
            MaterialAlertDialogBuilder(this)
                .setTitle("اختر إجراء")
                .setItems(options) { _, which ->
                    if (isAdmin) {
                        when (which) {
                            0 -> deleteFileAndRemoveFromList(fileName)
                            1 -> shareFile(fileName)
                            2 -> exportFileData(fileName)
                            3 -> exportTrackingData(fileName)
                            4 -> showTrackingStatistics(fileName)
                        }
                    } else {
                        when (which) {
                            0 -> deleteFileAndRemoveFromList(fileName)
                            1 -> showTrackingStatistics(fileName)
                        }
                    }
                }
                .setNegativeButton("إلغاء", null)
                .show()
            true
        }

        // Search button logic
        findViewById<Button>(R.id.btnSearch).setOnClickListener {
            showDynamicSearchDialog()
        }

        studentDb = StudentDatabase.getDatabase(this)
        studentDao = studentDb.studentDataDao()
        trackingDao = studentDb.studentTrackingDao()
        trackingSyncManager = TrackingSyncManager(this, trackingDao)
    }
    
    private fun showDynamicSearchDialog() {
        // Get the first 3 headers from all imported files
        val firstThreeHeaders = getFirstThreeHeaders()
        
        if (firstThreeHeaders.isEmpty()) {
            Snackbar.make(
                findViewById(android.R.id.content),
                "لا توجد ملفات مستوردة للبحث فيها",
                Snackbar.LENGTH_LONG
            ).show()
            return
        }
        
        // Create input fields for each of the first 3 headers
        val inputMap = mutableMapOf<String, EditText>()
        val layout = LinearLayout(this)
        layout.orientation = LinearLayout.VERTICAL
        layout.layoutDirection = View.LAYOUT_DIRECTION_RTL
        layout.textDirection = View.TEXT_DIRECTION_RTL
        layout.setPadding(32, 16, 32, 16)
        
        firstThreeHeaders.forEach { header ->
            val textView = TextView(this)
            textView.text = header
            textView.setPadding(8, 16, 8, 4)
            textView.setTypeface(null, Typeface.BOLD)
            textView.textSize = 16f
            
            val editText = EditText(this)
            editText.hint = "اكتب $header"
            editText.setPadding(8, 4, 8, 16)
            editText.setSingleLine()
            
            layout.addView(textView)
            layout.addView(editText)
            inputMap[header] = editText
        }
        
        // Add instruction text
        val instructionText = TextView(this)
        instructionText.text = "يرجى ملء حقل واحد على الأقل للبحث"
        instructionText.setPadding(8, 8, 8, 16)
        instructionText.gravity = Gravity.CENTER
        instructionText.setTextColor(ContextCompat.getColor(this, android.R.color.darker_gray))
        instructionText.textSize = 14f
        instructionText.setTypeface(null, Typeface.ITALIC)
        layout.addView(instructionText)
        
        val dialog = MaterialAlertDialogBuilder(this)
            .setTitle("البحث في البيانات")
            .setView(layout)
            .setPositiveButton("بحث") { _, _ ->
                val searchCriteria = inputMap.mapValues { it.value.text.toString().trim() }
                    .filter { it.value.isNotEmpty() }
                
                if (searchCriteria.isEmpty()) {
                    Snackbar.make(
                        findViewById(android.R.id.content),
                        "يرجى ملء حقل واحد على الأقل",
                        Snackbar.LENGTH_SHORT
                    ).show()
                    return@setPositiveButton
                }
                
                performDynamicSearch(searchCriteria)
            }
            .setNegativeButton("إلغاء", null)
            .create()
            
        dialog.show()
        
        // Focus on the first input field
        if (inputMap.isNotEmpty()) {
            val firstInput = inputMap.values.first()
            firstInput.requestFocus()
            val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as android.view.inputmethod.InputMethodManager
            imm.showSoftInput(firstInput, android.view.inputmethod.InputMethodManager.SHOW_IMPLICIT)
        }
    }
    
    private fun getFirstThreeHeaders(): List<String> {
        val headerPriorityMap = mutableMapOf<String, Int>()
        
        // Collect headers from all files and track their position priority
        fileNames.forEach { fileName ->
            loadFileHeaders(fileName)?.let { headers ->
                headers.take(3).forEachIndexed { index, header ->
                    // Keep track of the earliest position where each header appears
                    val currentPriority = headerPriorityMap[header] ?: Int.MAX_VALUE
                    if (index < currentPriority) {
                        headerPriorityMap[header] = index
                    }
                }
            }
        }
        
        // Sort headers by their position priority and return first 3
        return headerPriorityMap.toList()
            .sortedBy { it.second }
            .take(3)
            .map { it.first }
    }
    
    private fun performDynamicSearch(searchCriteria: Map<String, String>) {
        // Show loading indicator
        val loadingDialog = AlertDialog.Builder(this)
            .setTitle("جاري البحث...")
            .setMessage("يرجى الانتظار")
            .setCancelable(false)
            .create()
        loadingDialog.show()
        
        lifecycleScope.launch {
            try {
                Log.d("DynamicSearchDebug", "Starting dynamic search with criteria: $searchCriteria")
                
                // Get all students from database
                val allStudents = studentDao.getAll()
                Log.d("DynamicSearchDebug", "Processing ${allStudents.size} student records")
                
                // Filter and score students based on search criteria
                val scoredStudents = allStudents.mapNotNull { student ->
                    try {
                        val fields: Map<String, String> = Gson().fromJson(
                            student.allFields,
                            object : TypeToken<Map<String, String>>() {}.type
                        )
                        
                        var totalScore = 0
                        var matchCount = 0
                        
                        // Check if student matches ALL provided search criteria and calculate score
                        val matchesAll = searchCriteria.all { (searchHeader, searchValue) ->
                            val normalizedSearchValue = normalizeArabicForSearch(searchValue.trim())
                            
                            // Search in the specific header field
                            fields[searchHeader]?.let { fieldValue ->
                                val normalizedFieldValue = normalizeArabicForSearch(fieldValue.trim())
                                
                                // Calculate match score and check if it matches
                                when {
                                    // Exact match (highest priority)
                                    normalizedFieldValue.equals(normalizedSearchValue, ignoreCase = true) -> {
                                        totalScore += 100
                                        matchCount++
                                        true
                                    }
                                    
                                    // Word boundary match (medium-high priority) - search value as complete word
                                    isCompleteWordMatch(normalizedFieldValue, normalizedSearchValue) -> {
                                        totalScore += 80
                                        matchCount++
                                        true
                                    }
                                    
                                    // Starts with match (medium priority) - but only if search is long enough
                                    normalizedSearchValue.length >= 3 &&
                                    normalizedFieldValue.startsWith(normalizedSearchValue, ignoreCase = true) -> {
                                        totalScore += 60
                                        matchCount++
                                        true
                                    }
                                    
                                    // Contains match (lowest priority, with stricter requirements)
                                    normalizedSearchValue.length >= 4 && 
                                    normalizedFieldValue.length <= normalizedSearchValue.length + 3 &&
                                    normalizedFieldValue.contains(normalizedSearchValue, ignoreCase = true) -> {
                                        totalScore += 30
                                        matchCount++
                                        true
                                    }
                                    
                                    else -> false
                                }
                            } ?: false
                        }
                        
                        // Only return students that match all criteria with their score
                        if (matchesAll) {
                            Pair(student, totalScore)
                        } else {
                            null
                        }
                    } catch (e: Exception) {
                        Log.e("DynamicSearchDebug", "Error processing student ${student.uid}: ${e.message}")
                        null
                    }
                }
                
                // Sort by score (best matches first) and extract students
                val matchingStudents = scoredStudents
                    .sortedByDescending { it.second }
                    .map { it.first }
                
                Log.d("DynamicSearchDebug", "Found ${matchingStudents.size} matching students")
                
                runOnUiThread {
                    loadingDialog.dismiss()
                    
                    if (matchingStudents.isEmpty()) {
                        Snackbar.make(
                            findViewById(android.R.id.content),
                            "لم يتم العثور على أي نتيجة. جرب معايير بحث أخرى.",
                            Snackbar.LENGTH_LONG
                        ).show()
                        return@runOnUiThread
                    }
                    
                    // Show search results directly here
                    val resultMessage = when {
                        matchingStudents.size > 1000 -> "تم العثور على ${matchingStudents.size} نتيجة (عدد كبير - قد يبطئ التطبيق)"
                        matchingStudents.size > 500 -> "تم العثور على ${matchingStudents.size} نتيجة (عدد كبير)"
                        else -> "تم العثور على ${matchingStudents.size} نتيجة"
                    }
                    
                    val dialog = MaterialAlertDialogBuilder(this@MainActivity)
                        .setTitle("نتائج البحث")
                    val container = LinearLayout(this@MainActivity)
                    container.orientation = LinearLayout.VERTICAL
                    
                    // Add result count text
                    val resultCountText = TextView(this@MainActivity)
                    resultCountText.text = resultMessage
                    resultCountText.setPadding(16, 16, 16, 8)
                    resultCountText.gravity = Gravity.CENTER
                    container.addView(resultCountText)
                    
                    // Add instruction text
                    val instructionText = TextView(this@MainActivity)
                    instructionText.text = "اضغط على أي نتيجة لفتح البيانات "
                    instructionText.setPadding(16, 8, 16, 16)
                    instructionText.gravity = Gravity.CENTER
                    instructionText.setTextColor(resources.getColor(android.R.color.darker_gray, null))
                    instructionText.textSize = 14f
                    container.addView(instructionText)
                    
                    val metrics = resources.displayMetrics
                    val listView = ListView(this@MainActivity)
                    
                    // Show all matching results
                    val displayMatches = matchingStudents
                    
                    // Create a custom adapter for better results display
                    val adapter = object : ArrayAdapter<StudentData>(this@MainActivity, android.R.layout.simple_list_item_2, android.R.id.text1, displayMatches) {
                        override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
                            val view = super.getView(position, convertView, parent)
                            val student = getItem(position)!!
                            
                            // Get the fields data
                            val fields: Map<String, String> = try {
                                Gson().fromJson(student.allFields, object : TypeToken<Map<String, String>>() {}.type)
                            } catch (e: Exception) {
                                mapOf()
                            }
                            
                            // Set the main text (name)
                            val text1 = view.findViewById<TextView>(android.R.id.text1)
                            text1.text = student.name
                            text1.setTypeface(null, Typeface.BOLD)
                            
                            // Set the secondary text with comprehensive details
                            val text2 = view.findViewById<TextView>(android.R.id.text2)
                            val detailsLines = mutableListOf<String>()
                            
                            // First line: ID and Department
                            val firstLineBuilder = StringBuilder()
                            if (student.studentId.isNotBlank()) {
                                firstLineBuilder.append("رقم: ${student.studentId}")
                            }
                            if (student.department.isNotBlank()) {
                                if (firstLineBuilder.isNotEmpty()) firstLineBuilder.append(" | ")
                                firstLineBuilder.append("قسم: ${student.department}")
                            }
                            if (firstLineBuilder.isNotEmpty()) {
                                detailsLines.add(firstLineBuilder.toString())
                            }
                            
                            // Second line: Show ALL available fields to distinguish entries
                            val allFieldsBuilder = StringBuilder()
                            var fieldCount = 0
                            
                            // Get common field names that help distinguish students
                            val distinctiveFields = listOf(
                                "الصف", "المستوى", "التخصص", "المجموعة", 
                                "الشعبة", "الفرع", "السنة", "الفصل",
                                "رقم الهاتف", "الهاتف", "الجوال", 
                                "اسم الأب", "اسم الأم", "الأب", "الأم",
                                "العنوان", "المدينة", "المحافظة", 
                                "تاريخ الميلاد", "الميلاد", "العمر",
                                "الجنس", "الجنسية", "الرقم الوطني", 
                                "البريد", "الايميل", "التقدير", "المعدل"
                            )
                            
                            for (distinctiveField in distinctiveFields) {
                                fields.entries.find { (key, _) -> 
                                    key.contains(distinctiveField, ignoreCase = true)
                                }?.let { (key, value) ->
                                    if (value.isNotBlank() && fieldCount < 6) { // Show up to 6 fields
                                        if (allFieldsBuilder.isNotEmpty()) allFieldsBuilder.append(" | ")
                                        
                                        // Use shorter labels for space efficiency
                                        val shortLabel = when {
                                            key.contains("الصف") -> "صف"
                                            key.contains("المستوى") -> "مستوى"
                                            key.contains("التخصص") -> "تخصص"
                                            key.contains("المجموعة") -> "مجم"
                                            key.contains("الشعبة") -> "شعبة"
                                            key.contains("رقم الهاتف") || key.contains("الهاتف") -> "هاتف"
                                            key.contains("اسم الأب") || key.contains("الأب") -> "الأب"
                                            key.contains("اسم الأم") || key.contains("الأم") -> "الأم"
                                            key.contains("العنوان") -> "عنوان"
                                            key.contains("المدينة") -> "مدينة"
                                            key.contains("تاريخ الميلاد") || key.contains("الميلاد") -> "ميلاد"
                                            key.contains("الجنسية") -> "جنسية"
                                            key.contains("الرقم الوطني") -> "وطني"
                                            else -> key.take(8) // Use first 8 characters of original key
                                        }
                                        
                                        allFieldsBuilder.append("$shortLabel: ${value.take(12)}")
                                        fieldCount++
                                    }
                                }
                            }
                            
                            if (allFieldsBuilder.isNotEmpty()) {
                                detailsLines.add(allFieldsBuilder.toString())
                            }
                            
                            // Third line: Show any remaining important fields
                            val remainingBuilder = StringBuilder()
                            
                            // Add any other distinctive fields to help identify the specific student
                            val additionalFields = listOf(
                                "العمر", "اللقب", "الكنية", "الرقم الوطني", 
                                "البريد الالكتروني", "الايميل", "الحالة المدنية",
                                "الجنس", "الدين", "اللغة", "الجنسية"
                            )

                            


                            if (remainingBuilder.isNotEmpty()) {
                                detailsLines.add(remainingBuilder.toString())
                            }
                            
                            // Add source file name
                            detailsLines.add("الملف: ${student.sourceFileName}")
                            
                            // Combine all detail lines with line breaks
                            text2.text = detailsLines.joinToString("\n")
                            text2.setTextColor(ContextCompat.getColor(context, android.R.color.darker_gray))
                            text2.textSize = 12f
                            text2.maxLines = 6 // Allow up to 6 lines for more info
                            text2.setSingleLine(false)
                            text2.setLineSpacing(4f, 1.1f) // Add some line spacing for readability
                            
                            // Add padding to the entire view for better appearance
                            view.setPadding(16, 12, 16, 12)
                            
                            return view
                        }
                    }
                    
                    listView.adapter = adapter
                    
                    // Enable listView interaction to open student card directly
                    listView.setOnItemClickListener { _, _, position, _ ->
                        val student = adapter.getItem(position)!!
                        try {
                            val allFieldsMap: HashMap<String, String> = Gson().fromJson(
                                student.allFields, 
                                object : TypeToken<HashMap<String, String>>() {}.type
                            )
                            val intent = Intent(this@MainActivity, StudentIdActivity::class.java)
                            intent.putExtra("studentFields", HashMap(allFieldsMap))
                            intent.putExtra("fileName", student.sourceFileName)
                            intent.putExtra("rowIndex", student.uid)
                            intent.putExtra("headers", allFieldsMap.keys.toTypedArray())
                            intent.putExtra("isAdmin", isAdmin)
                            studentEditLauncher.launch(intent)
                        } catch (e: Exception) {
                            Log.e("DynamicSearchDebug", "Error opening student card: ${e.message}")
                            Snackbar.make(
                                findViewById(android.R.id.content),
                                "حدث خطأ أثناء فتح بيانات الطالب",
                                Snackbar.LENGTH_SHORT
                            ).show()
                        }
                    }
                    
                    // Set ListView height to 0 with weight 1
                    val listParams = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f
                    )
                    listView.layoutParams = listParams
                    container.addView(listView)
                    
                    val alert = dialog.setNegativeButton("إلغاء", null).create()
                    alert.setView(container)
                    alert.setOnShowListener {
                        alert.window?.setLayout((metrics.widthPixels * 0.95).toInt(), (metrics.heightPixels * 0.9).toInt())
                    }
                    alert.show()
                }
            } catch (e: Exception) {
                Log.e("DynamicSearchDebug", "Dynamic search failed: ${e.message}", e)
                runOnUiThread {
                    loadingDialog.dismiss()
                    Snackbar.make(
                        findViewById(android.R.id.content),
                        "حدث خطأ أثناء البحث. يرجى المحاولة مرة أخرى.",
                        Snackbar.LENGTH_LONG
                    ).show()
                }
            }
        }
    }

    private fun showRoleSelectionDialog(prefs: SharedPreferences) {
        MaterialAlertDialogBuilder(this)
            .setTitle("اختر وضع التطبيق")
            .setMessage("يرجى اختيار وضع الاستخدام:")
            .setPositiveButton("مدير") { _, _ ->
                showAdminPasswordDialog(prefs)
            }
            .setNegativeButton("ضيف") { _, _ ->
                isAdmin = false
                prefs.edit().putBoolean("isAdmin", false).apply()
                setupUiForMode()
            }
            .setCancelable(false)
            .show()
    }

    private fun showAdminPasswordDialog(prefs: SharedPreferences) {
        val input = EditText(this)
        input.hint = "كلمة مرور المدير"
        MaterialAlertDialogBuilder(this)
            .setTitle("تسجيل دخول المدير")
            .setView(input)
            .setPositiveButton("تأكيد", null)
            .setNegativeButton("رجوع") { dialog, _ ->
                dialog.dismiss()
                showRoleSelectionDialog(prefs)
            }
            .setCancelable(false)
            .create().apply {
                setOnShowListener {
                    getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                        val entered = input.text.toString()
                        if (entered == "hamza#1300") {
                            isAdmin = true
                            prefs.edit().putBoolean("isAdmin", true).apply()
                            setupUiForMode()
                            dismiss()
                        } else {
                            input.error = "كلمة المرور غير صحيحة! حاول مرة أخرى."
                        }
                    }
                }
            }.show()
    }

    private fun setupUiForMode() {
        // Hide or disable editing/importing features for guests
        val btnImportData = findViewById<Button>(R.id.btnImportData)
        val btnImportTracking: Button? = findViewById(R.id.btnImportTracking)
        if (!isAdmin) {
            findViewById<Button>(R.id.btnAdd)?.visibility = View.GONE
            btnImportData.visibility = View.VISIBLE
            btnImportTracking?.visibility = View.VISIBLE
        } else {
            findViewById<Button>(R.id.btnAdd)?.visibility = View.VISIBLE
            btnImportData.visibility = View.GONE
            btnImportTracking?.visibility = View.GONE
        }
        btnImportData.setOnClickListener {
            pickImportZipFile()
        }
        btnImportTracking?.setOnClickListener {
            importTrackingLauncher.launch("application/zip")
        }
        // You can add more UI restrictions here as needed
    }

    private fun pickImportZipFile() {
        importZipLauncher.launch("application/zip")
    }

    private fun importDataFromZip(uri: android.net.Uri) {
        lifecycleScope.launch {
            try {
                val tempDir = File(getExternalFilesDir(null), "import_${System.currentTimeMillis()}")
                tempDir.mkdirs()
                // Copy encrypted ZIP to temp dir
                val encryptedZipFile = File(tempDir, "import_encrypted.zip")
                contentResolver.openInputStream(uri)?.use { input ->
                    encryptedZipFile.outputStream().use { output ->
                        input.copyTo(output)
                    }
                }
                // Decrypt
                val zipFile = File(tempDir, "import.zip")
                decryptFile(encryptedZipFile, zipFile)
                // Unzip
                unzip(zipFile, tempDir)
                // Read wanted.json
                val jsonFile = File(tempDir, "wanted.json")
                if (!jsonFile.exists()) throw Exception("wanted.json not found in ZIP")
                val wanted: List<StudentData> = Gson().fromJson(jsonFile.readText(), object : TypeToken<List<StudentData>>() {}.type)
                // Copy images to app storage
                wanted.forEach { student ->
                    val imagePath = student.imagePath
                    if (!imagePath.isNullOrEmpty()) {
                        val imgFile = File(tempDir, File(imagePath).name)
                        if (imgFile.exists()) {
                            val destFile = File(filesDir, imgFile.name)
                            imgFile.copyTo(destFile, overwrite = true)
                        }
                    }
                }
                // Insert wanted into DB
                studentDao.insertAll(wanted)
                // Add file name to SharedPreferences and update UI
                if (wanted.isNotEmpty()) {
                    val fileName = wanted[0].sourceFileName
                    val prefs = getSharedPreferences("imported_files", MODE_PRIVATE)
                    val files = prefs.getStringSet("files", mutableSetOf())?.toMutableSet() ?: mutableSetOf()
                    if (!files.contains(fileName)) {
                        files.add(fileName)
                        prefs.edit().putStringSet("files", files).apply()
                    }
                    runOnUiThread {
                        val updatedFileNames = loadFileNames()
                        fileNames.clear()
                        fileNames.addAll(updatedFileNames)
                        adapter.clear()
                        adapter.addAll(updatedFileNames)
                        adapter.notifyDataSetChanged()
                    }
                }
                Snackbar.make(findViewById(android.R.id.content), "تم استيراد البيانات بنجاح", Snackbar.LENGTH_LONG).show()
                tempDir.deleteRecursively()
            } catch (e: Exception) {
                e.printStackTrace()
                Snackbar.make(findViewById(android.R.id.content), "فشل الاستيراد: ${e.message}", Snackbar.LENGTH_LONG).show()
            }
        }
    }

    private fun unzip(zipFile: File, targetDir: File) {
        java.util.zip.ZipInputStream(zipFile.inputStream()).use { zis ->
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

    // --- File import, parsing, and persistence ---
    private fun askHeaderRow(uri: Uri) {
        val editText = EditText(this)
        editText.inputType = android.text.InputType.TYPE_CLASS_NUMBER
        editText.hint = "رقم صف العناوين"
        MaterialAlertDialogBuilder(this)
            .setTitle("أدخل رقم صف العناوين")
            .setView(editText)
            .setPositiveButton("موافق") { _, _ ->
                val rowNum = editText.text.toString().toIntOrNull() ?: 1
                importExcelFile(uri, rowNum - 1) // zero-based index
            }
            .setNegativeButton("إلغاء", null)
            .show()
    }

    private fun importExcelFile(uri: Uri, headerRowIndex: Int) {
        try {
            val fileName = getFileName(uri)
            val inputStream = contentResolver.openInputStream(uri)
            val workbook = WorkbookFactory.create(inputStream)
            val sheet = workbook.getSheetAt(0)

            // --- Extract images and map to row numbers ---
            val rowToImagePath = mutableMapOf<Int, String>()
            if (workbook is XSSFWorkbook && sheet is XSSFSheet) {
                val drawings = sheet.createDrawingPatriarch() as? XSSFDrawing
                drawings?.shapes?.forEach { shape ->
                    if (shape is XSSFPicture) {
                        val anchor = shape.anchor
                        if (anchor is ClientAnchor) {
                            val row = anchor.row1
                            val pictureData = shape.pictureData
                            val ext = pictureData.suggestFileExtension()
                            val imgFileName = "${fileName}_row${row + 1}_img.$ext"
                            val imgFile = File(filesDir, imgFileName)
                            FileOutputStream(imgFile).use { it.write(pictureData.data) }
                            rowToImagePath[row] = imgFile.absolutePath
                            // Save image path to SharedPreferences for persistence
                            saveImagePath(fileName, row, imgFile.absolutePath)
                        }
                    }
                }
            }
            // --- End image extraction ---

            val headerRow = sheet.getRow(headerRowIndex)
            val headers = mutableListOf<String>()
            for (cell in headerRow) { headers.add(cell.toString()) }

            val wanted = mutableListOf<StudentData>()
            for (i in headerRowIndex + 1..sheet.lastRowNum) {
                val row = sheet.getRow(i) ?: continue
                val fields = mutableMapOf<String, String>()
                for (j in headers.indices) {
                    val cell = row.getCell(j)
                    fields[headers[j]] = cell?.toString() ?: ""
                }
                // Attach image path if found for this row
                rowToImagePath[i]?.let { fields["صورة"] = it }
                // Map fields to StudentData entity
                val name = fields["name"] ?: fields["اسم"] ?: fields["الاسم"] ?: fields["الأسم"] ?: fields["الاسم والنسبة"] ?: ""
                val studentId = fields["id"] ?: fields["studentId"] ?: fields["الرقم الجامعي"] ?: ""
                val department = fields["department"] ?: fields["القسم"] ?: ""
                val imagePath = fields["صورة"]
                wanted.add(StudentData(uid = 0, name = name, studentId = studentId, department = department, imagePath = imagePath, allFields = Gson().toJson(fields), sourceFileName = fileName))
            }

            // Save to Room DB
            lifecycleScope.launch {
                studentDao.insertAll(wanted)
                // After import, reload file names from persistent storage and update UI
                runOnUiThread {
                    val updatedFileNames = loadFileNames()
                    if (!updatedFileNames.contains(fileName)) {
                        updatedFileNames.add(fileName)
                        // Save back to SharedPreferences
                        val prefs = getSharedPreferences("imported_files", MODE_PRIVATE)
                        prefs.edit().putStringSet("files", updatedFileNames.toSet()).apply()
                    }
                    adapter.clear()
                    adapter.addAll(updatedFileNames)
                    adapter.notifyDataSetChanged()
                    fileNames.clear()
                    fileNames.addAll(updatedFileNames)
                }
            }

            // Save file to app storage
            saveFileToAppStorage(uri, fileName)

            // Save data in memory
            if (!fileNames.contains(fileName)) {
                fileNames.add(fileName)
                saveFileName(fileName)
            }
            fileData[fileName] = wanted
            adapter.notifyDataSetChanged()
            saveHeaderRowIndex(fileName, headerRowIndex)
            
            // Save headers for this file for dynamic search
            saveFileHeaders(fileName, headers)
            Snackbar.make(findViewById(android.R.id.content), "تم استيراد الملف بنجاح", Snackbar.LENGTH_SHORT).show()
        } catch (e: Exception) {
            e.printStackTrace()
            Snackbar.make(findViewById(android.R.id.content), "حدث خطأ أثناء قراءة الملف", Snackbar.LENGTH_LONG).show()
        }
    }

    private fun saveFileToAppStorage(uri: Uri, fileName: String) {
        val inputStream = contentResolver.openInputStream(uri)
        val file = File(filesDir, fileName)
        val outputStream = FileOutputStream(file)
        inputStream?.copyTo(outputStream)
        inputStream?.close()
        outputStream.close()
    }

    @SuppressLint("Range")
    private fun getFileName(uri: Uri): String {
        var result: String? = null
        if (uri.scheme == "content") {
            val cursor = contentResolver.query(uri, null, null, null, null)
            cursor?.use {
                if (it.moveToFirst()) {
                    result = it.getString(it.getColumnIndex(OpenableColumns.DISPLAY_NAME))
                }
            }
        }
        if (result == null) {
            result = uri.path
            val cut = result?.lastIndexOf('/')
            if (cut != -1 && cut != null) {
                result = result?.substring(cut + 1)
            }
        }
        return result ?: "file.xlsx"
    }

    private fun saveFileName(fileName: String) {
        val prefs = getSharedPreferences("imported_files", MODE_PRIVATE)
        val files = prefs.getStringSet("files", mutableSetOf())?.toMutableSet() ?: mutableSetOf()
        files.add(fileName)
        prefs.edit().putStringSet("files", files).apply()
    }

    private fun loadFileNames(): MutableList<String> {
        val prefs = getSharedPreferences("imported_files", MODE_PRIVATE)
        return prefs.getStringSet("files", mutableSetOf())?.toMutableList() ?: mutableListOf()
    }

    private fun saveHeaderRowIndex(fileName: String, headerRowIndex: Int) {
        val prefs = getSharedPreferences("imported_files", MODE_PRIVATE)
        prefs.edit().putInt("header_row_$fileName", headerRowIndex).apply()
    }

    private fun loadHeaderRowIndex(fileName: String): Int {
        val prefs = getSharedPreferences("imported_files", MODE_PRIVATE)
        return prefs.getInt("header_row_$fileName", 0)
    }

    private fun saveImagePath(fileName: String, rowIndex: Int, imagePath: String) {
        val prefs = getSharedPreferences("imported_files", MODE_PRIVATE)
        prefs.edit().putString("image_path_${fileName}_$rowIndex", imagePath).apply()
    }

    private fun loadImagePath(fileName: String, rowIndex: Int): String? {
        val prefs = getSharedPreferences("imported_files", MODE_PRIVATE)
        return prefs.getString("image_path_${fileName}_$rowIndex", null)
    }
    
    private fun saveFileHeaders(fileName: String, headers: List<String>) {
        val prefs = getSharedPreferences("imported_files", MODE_PRIVATE)
        val headersJson = Gson().toJson(headers)
        prefs.edit().putString("headers_$fileName", headersJson).apply()
    }
    
    private fun loadFileHeaders(fileName: String): List<String>? {
        val prefs = getSharedPreferences("imported_files", MODE_PRIVATE)
        val headersJson = prefs.getString("headers_$fileName", null)
        return if (headersJson != null) {
            try {
                Gson().fromJson(headersJson, object : TypeToken<List<String>>() {}.type)
            } catch (e: Exception) {
                null
            }
        } else {
            null
        }
    }
    
    private fun getAllAvailableHeaders(): List<String> {
        val allHeaders = mutableSetOf<String>()
        fileNames.forEach { fileName ->
            loadFileHeaders(fileName)?.let { headers ->
                allHeaders.addAll(headers)
            }
        }
        return allHeaders.toList()
    }

    private fun deleteFileAndRemoveFromList(fileName: String) {
        val prefs = getSharedPreferences("imported_files", MODE_PRIVATE)
        val files = prefs.getStringSet("files", mutableSetOf())?.toMutableSet() ?: mutableSetOf()
        files.remove(fileName)
        prefs.edit().putStringSet("files", files).apply()

        // Clean up saved image paths for this file
        val allKeys = prefs.all.keys.toList()
        val editor = prefs.edit()
        for (key in allKeys) {
            if (key.startsWith("image_path_") && key.contains(fileName)) {
                editor.remove(key)
            }
        }
        editor.apply()

        fileNames.remove(fileName)
        fileData.remove(fileName)
        adapter.notifyDataSetChanged()
        val file = File(filesDir, fileName)
        if (file.exists()) file.delete()
        Snackbar.make(findViewById(android.R.id.content), "تم حذف الملف", Snackbar.LENGTH_SHORT).show()

        lifecycleScope.launch {
            studentDao.deleteBySourceFileName(fileName)
        }
    }

    private fun shareFile(fileName: String) {
        val file = File(filesDir, fileName)
        if (!file.exists()) {
            Snackbar.make(findViewById(android.R.id.content), "الملف غير موجود", Snackbar.LENGTH_SHORT).show()
            return
        }
        val uri = androidx.core.content.FileProvider.getUriForFile(
            this,
            "$packageName.fileprovider",
            file
        )
        val intent = Intent(Intent.ACTION_SEND)
        intent.type = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
        intent.putExtra(Intent.EXTRA_STREAM, uri)
        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        startActivity(Intent.createChooser(intent, "مشاركة الملف"))
    }

    private fun exportFileToPublic(fileName: String) {
        try {
            val srcFile = File(filesDir, fileName)
            val destDir = getExternalFilesDir(Environment.DIRECTORY_DOCUMENTS)
            val destFile = File(destDir, fileName)
            srcFile.copyTo(destFile, overwrite = true)
            Snackbar.make(findViewById(android.R.id.content), "تم تصدير الملف إلى Documents: ${destFile.absolutePath}", Snackbar.LENGTH_LONG).show()
        } catch (e: Exception) {
            e.printStackTrace()
            Snackbar.make(findViewById(android.R.id.content), "حدث خطأ أثناء التصدير", Snackbar.LENGTH_LONG).show()
        }
    }

    fun normalizeArabic(input: String): String {
        var text = input.trim()
        
        // Handle empty or null input
        if (text.isEmpty()) return text

        // Remove all diacritics (tashkeel)
        text = text.replace(Regex("[\\u064B-\\u0652\\u0670\\u0640]"), "")
        
        // Normalize different forms of Alef
        text = text.replace(Regex("[أإآا]"), "ا")
        
        // Normalize different forms of Ya
        text = text.replace(Regex("[يىئ]"), "ي")
        
        // Normalize Ta Marbuta and Ha
        text = text.replace("ة", "ه")
        
        // Normalize different forms of Hamza
        text = text.replace(Regex("[ؤء]"), "و")
        
        // Remove definite article "ال" at the beginning of words
        text = text.replace(Regex("\\\\bال([^\\\\s])"), "$1")
        
        // Normalize multiple spaces to single space
        text = text.replace(Regex("\\\\s+"), " ")
        
        // Remove common connecting characters that don't affect meaning
        text = text.replace("ـ", "") // Tatweel
        
        return text.trim().lowercase()
    }
    
    /**
     * Check if search term matches as a complete word (not substring)
     */
    private fun isCompleteWordMatch(fieldValue: String, searchValue: String): Boolean {
        // Split field value into words and check if any word exactly matches search value
        val fieldWords = fieldValue.split(Regex("\\s+")).filter { it.isNotEmpty() }
        return fieldWords.any { word -> word.equals(searchValue, ignoreCase = true) }
    }
    
    /**
     * More conservative normalization for search to avoid false matches
     */
    fun normalizeArabicForSearch(input: String): String {
        var text = input.trim()
        
        // Handle empty or null input
        if (text.isEmpty()) return text

        // Remove all diacritics (tashkeel) - this is safe
        text = text.replace(Regex("[\\u064B-\\u0652\\u0670\\u0640]"), "")
        
        // Only normalize Alef variations - this is usually safe
        text = text.replace(Regex("[أإآا]"), "ا")
        
        // Be more conservative with Ya normalization - only normalize obvious cases
        text = text.replace("ى", "ي") // Only final Ya, not all variants
        
        // Don't normalize Ta Marbuta to avoid false matches
        // Don't remove "ال" prefix to avoid false matches like ليلى vs الخليلي
        
        // Normalize multiple spaces to single space
        text = text.replace(Regex("\\s+"), " ")
        
        // Remove tatweel (connecting character)
        text = text.replace("ـ", "")
        
        return text.trim().lowercase()
    }




    /**
     * Refresh file data from Excel file to ensure we have the latest changes
     */
    private fun refreshFileData(fileName: String): List<StudentData>? {
        val file = File(filesDir, fileName)
        if (!file.exists()) return null

        try {
            val inputStream = FileInputStream(file)
            val workbook = WorkbookFactory.create(inputStream)
            val sheet = workbook.getSheetAt(0)
            val headerRowIndex = loadHeaderRowIndex(fileName)

            // --- Extract images and map to row numbers ---
            val rowToImagePath = mutableMapOf<Int, String>()
            if (workbook is XSSFWorkbook && sheet is XSSFSheet) {
                val drawings = sheet.createDrawingPatriarch() as? XSSFDrawing
                drawings?.shapes?.forEach { shape ->
                    if (shape is XSSFPicture) {
                        val anchor = shape.anchor
                        if (anchor is ClientAnchor) {
                            val row = anchor.row1
                            val pictureData = shape.pictureData
                            val ext = pictureData.suggestFileExtension()
                            val imgFileName = "${fileName}_row${row + 1}_img.$ext"
                            val imgFile = File(filesDir, imgFileName)
                            // Only extract if the image doesn't already exist
                            if (!imgFile.exists()) {
                                FileOutputStream(imgFile).use { it.write(pictureData.data) }
                            }
                            rowToImagePath[row] = imgFile.absolutePath
                            // Save image path to SharedPreferences for persistence
                            saveImagePath(fileName, row, imgFile.absolutePath)
                        }
                    }
                }
            }
            // --- End image extraction ---

            val headerRow = sheet.getRow(headerRowIndex)
            val headers = mutableListOf<String>()
            for (cell in headerRow) { headers.add(cell.toString()) }
            val loadedwanted = mutableListOf<StudentData>()
            for (i in headerRowIndex + 1..sheet.lastRowNum) {
                val row = sheet.getRow(i) ?: continue
                val fields = mutableMapOf<String, String>()
                for (j in headers.indices) {
                    val cell = row.getCell(j)
                    fields[headers[j]] = cell?.toString() ?: ""
                }
                // Attach image path if found for this row
                rowToImagePath[i]?.let { fields["صورة"] = it }
                val name = fields["name"] ?: fields["اسم"] ?: fields["الاسم"] ?: fields["الأسم"] ?: fields["الاسم والنسبة"] ?: ""
                val studentId = fields["id"] ?: fields["studentId"] ?: fields["الرقم الجامعي"] ?: ""
                val department = fields["department"] ?: fields["القسم"] ?: ""
                val imagePath = fields["صورة"]
                loadedwanted.add(StudentData(uid = 0, name = name, studentId = studentId, department = department, imagePath = imagePath, allFields = Gson().toJson(fields), sourceFileName = fileName))
            }

            // Update the in-memory data
            fileData[fileName] = loadedwanted
            return loadedwanted
        } catch (e: Exception) {
            e.printStackTrace()
            return null
        }
    }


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

    fun exportFileData(fileName: String) {
        lifecycleScope.launch {
            try {
                val wanted = studentDao.getAll().filter { it.sourceFileName == fileName }
                if (wanted.isEmpty()) {
                    Snackbar.make(findViewById(android.R.id.content), "لا يوجد بيانات لتصديرها", Snackbar.LENGTH_LONG).show()
                    return@launch
                }
                val json = Gson().toJson(wanted)
                val exportDir = File(getExternalFilesDir(null), "export_${System.currentTimeMillis()}")
                exportDir.mkdirs()
                val jsonFile = File(exportDir, "wanted.json")
                jsonFile.writeText(json)
                // Copy images
                wanted.forEach { student ->
                    val imagePath = student.imagePath
                    if (!imagePath.isNullOrEmpty()) {
                        val imgFile = File(imagePath)
                        if (imgFile.exists()) {
                            imgFile.copyTo(File(exportDir, imgFile.name), overwrite = true)
                        }
                    }
                }
                // Zip the folder
                val zipFile = File(getExternalFilesDir(null), "${fileName}_data.zip")
                zipDirectory(exportDir, zipFile)
                // Encrypt the ZIP
                val encryptedZip = File(getExternalFilesDir(null), "${fileName}_data_encrypted.zip")
                encryptFile(zipFile, encryptedZip)
                // Share the encrypted ZIP
                val uri = FileProvider.getUriForFile(this@MainActivity, "$packageName.fileprovider", encryptedZip)
                val intent = Intent(Intent.ACTION_SEND)
                intent.type = "application/zip"
                intent.putExtra(Intent.EXTRA_STREAM, uri)
                intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                startActivity(Intent.createChooser(intent, "مشاركة بيانات الملف"))
                // Clean up temp export dir and unencrypted zip
                exportDir.deleteRecursively()
                zipFile.delete()
            } catch (e: Exception) {
                e.printStackTrace()
                Snackbar.make(findViewById(android.R.id.content), "فشل التصدير: ${e.message}", Snackbar.LENGTH_LONG).show()
            }
        }
    }

    private fun zipDirectory(sourceDir: File, zipFile: File) {
        java.util.zip.ZipOutputStream(zipFile.outputStream()).use { zos ->
            sourceDir.walkTopDown().forEach { file ->
                if (file.isFile) {
                    val entryName = file.relativeTo(sourceDir).path
                    zos.putNextEntry(java.util.zip.ZipEntry(entryName))
                    file.inputStream().copyTo(zos)
                    zos.closeEntry()
                }
            }
        }
    }
    
    // --- Tracking functionality ---
    
    /**
     * Export tracking data for a specific file
     */
    private fun exportTrackingData(fileName: String) {
        exportTrackingLauncher.launch("${fileName}_tracking.zip")
    }
    
    /**
     * Export tracking data to specified URI
     */
    private fun exportTrackingToUri(uri: Uri) {
        lifecycleScope.launch {
            try {
                // Get user identifier for export
                val userIdentifier = if (isAdmin) "admin" else "user_${System.currentTimeMillis()}"
                
                // Export tracking data
                val exportFile = trackingSyncManager.exportTrackingData(userIdentifier)
                
                if (exportFile != null) {
                    // Copy to user-selected location
                    contentResolver.openOutputStream(uri)?.use { output ->
                        exportFile.inputStream().use { input ->
                            input.copyTo(output)
                        }
                    }
                    
                    // Clean up temporary file
                    exportFile.delete()
                    
                    runOnUiThread {
                        Snackbar.make(
                            findViewById(android.R.id.content),
                            "تم تصدير بيانات التتبع بنجاح",
                            Snackbar.LENGTH_LONG
                        ).show()
                    }
                } else {
                    runOnUiThread {
                        Snackbar.make(
                            findViewById(android.R.id.content),
                            "لا يوجد بيانات تتبع للتصدير",
                            Snackbar.LENGTH_LONG
                        ).show()
                    }
                }
            } catch (e: Exception) {
                Log.e("TrackingExport", "Export failed", e)
                runOnUiThread {
                    Snackbar.make(
                        findViewById(android.R.id.content),
                        "فشل في تصدير بيانات التتبع: ${e.message}",
                        Snackbar.LENGTH_LONG
                    ).show()
                }
            }
        }
    }
    
    /**
     * Import tracking data from friends
     */
    private fun importTrackingData(uri: Uri) {
        // Show conflict resolution dialog first
        val options = arrayOf(
            "دمج الأحدث فقط",
            "الكتابة فوق الموجود", 
            "جمع العدادات والملاحظات",
            "تخطي المتعارض"
        )
        
        MaterialAlertDialogBuilder(this)
            .setTitle("كيف تريد التعامل مع البيانات المتعارضة؟")
            .setItems(options) { _, which ->
                val conflictResolution = when (which) {
                    0 -> ConflictResolution.MERGE_NEWER
                    1 -> ConflictResolution.OVERWRITE
                    2 -> ConflictResolution.MERGE_ADDITIVE
                    3 -> ConflictResolution.SKIP
                    else -> ConflictResolution.MERGE_NEWER
                }
                
                performTrackingImport(uri, conflictResolution)
            }
            .setNegativeButton("إلغاء", null)
            .show()
    }
    
    private fun performTrackingImport(uri: Uri, conflictResolution: ConflictResolution) {
        lifecycleScope.launch {
            try {
                // Show loading dialog
                val loadingDialog = MaterialAlertDialogBuilder(this@MainActivity)
                    .setTitle("جاري الاستيراد...")
                    .setMessage("يرجى الانتظار")
                    .setCancelable(false)
                    .create()
                
                runOnUiThread { loadingDialog.show() }
                
                val userIdentifier = if (isAdmin) "admin" else "user_${System.currentTimeMillis()}"
                val result = trackingSyncManager.importTrackingData(uri, userIdentifier, conflictResolution)
                
                runOnUiThread {
                    loadingDialog.dismiss()
                    
                    if (result.success) {
                        val message = "تم الاستيراد بنجاح!\n" +
                                "المستوردة: ${result.importedCount}\n" +
                                "المتعارضة: ${result.conflictCount}"
                        
                        MaterialAlertDialogBuilder(this@MainActivity)
                            .setTitle("نجح الاستيراد")
                            .setMessage(message)
                            .setPositiveButton("موافق", null)
                            .show()
                    } else {
                        MaterialAlertDialogBuilder(this@MainActivity)
                            .setTitle("فشل الاستيراد")
                            .setMessage("${result.message}\nالأخطاء: ${result.errorCount}")
                            .setPositiveButton("موافق", null)
                            .show()
                    }
                }
                
            } catch (e: Exception) {
                Log.e("TrackingImport", "Import failed", e)
                runOnUiThread {
                    MaterialAlertDialogBuilder(this@MainActivity)
                        .setTitle("خطأ في الاستيراد")
                        .setMessage("حدث خطأ أثناء استيراد البيانات: ${e.message}")
                        .setPositiveButton("موافق", null)
                        .show()
                }
            }
        }
    }
    
    /**
     * Show tracking statistics for a file
     */
    private fun showTrackingStatistics(fileName: String) {
        lifecycleScope.launch {
            try {
                val stats = trackingSyncManager.getTrackingStatistics(fileName)
                
                runOnUiThread {
                    val message = "إحصائيات التتبع لـ $fileName:\n\n" +
                            "المجموع الكلي: ${stats.totalRecords}\n" +
                            "لديها ملاحظات: ${stats.recordsWithNotes}\n" +
                            "تم التحقق منها: ${stats.verifiedRecords}\n" +
                            "إجمالي الفحوصات: ${stats.totalChecks}"
                    
                    MaterialAlertDialogBuilder(this@MainActivity)
                        .setTitle("إحصائيات التتبع")
                        .setMessage(message)
                        .setPositiveButton("موافق", null)
                        .show()
                }
            } catch (e: Exception) {
                Log.e("TrackingStats", "Failed to get statistics", e)
                runOnUiThread {
                    Snackbar.make(
                        findViewById(android.R.id.content),
                        "فشل في جلب الإحصائيات",
                        Snackbar.LENGTH_LONG
                    ).show()
                }
            }
        }
    }
    
    /**
     * Create or update tracking record for a student
     */
    suspend fun updateStudentTracking(
        studentData: StudentData,
        incrementCheck: Boolean = false,
        notes: String? = null,
        isVerified: Boolean? = null,
        status: String? = null
    ) {
        try {
            val identifier = StudentTracking.createIdentifierFromStudent(studentData)
            val currentTime = System.currentTimeMillis()
            
            var existingTracking = trackingDao.getTrackingByIdentifier(identifier, studentData.sourceFileName)
            
            if (existingTracking == null) {
                // Create new tracking record
                val newTracking = StudentTracking(
                    studentIdentifier = identifier,
                    sourceFile = studentData.sourceFileName,
                    checkCount = if (incrementCheck) 1 else 0,
                    notes = notes ?: "",
                    isVerified = isVerified ?: false,
                    status = status ?: "pending",
                    lastModified = currentTime,
                    modifiedBy = if (isAdmin) "admin" else "user"
                )
                trackingDao.insertTracking(newTracking)
            } else {
                // Update existing tracking
                val updatedTracking = existingTracking.copy(
                    checkCount = existingTracking.checkCount + if (incrementCheck) 1 else 0,
                    notes = notes ?: existingTracking.notes,
                    isVerified = isVerified ?: existingTracking.isVerified,
                    status = status ?: existingTracking.status,
                    lastModified = currentTime,
                    version = existingTracking.version + 1
                )
                trackingDao.updateTracking(updatedTracking)
            }
            
        } catch (e: Exception) {
            Log.e("TrackingUpdate", "Failed to update tracking", e)
        }
    }
}
