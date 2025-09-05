package com.example.hamzaosama

import android.content.Context
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.BaseAdapter
import androidx.core.content.ContextCompat
import android.view.Gravity

class StudentTableAdapter(
    private val context: Context,
    private val students: List<StudentData>,
    private val headers: List<String>
) : BaseAdapter() {

    override fun getCount(): Int = students.size

    override fun getItem(position: Int): Any = students[position]

    override fun getItemId(position: Int): Long = position.toLong()

    override fun getView(position: Int, convertView: View?, parent: ViewGroup?): View {
        val rowView = convertView ?: LayoutInflater.from(context)
            .inflate(R.layout.list_item_row, parent, false)
        val rowContainer = rowView.findViewById<LinearLayout>(R.id.rowContainer)
        rowContainer.removeAllViews()
        rowContainer.layoutDirection = View.LAYOUT_DIRECTION_RTL
        rowContainer.textDirection = View.TEXT_DIRECTION_RTL
        rowContainer.gravity = Gravity.CENTER_VERTICAL or Gravity.RIGHT

        val student = students[position]
        val isHeader = position == 0

        for (header in headers) {
            val cell = TextView(context)
            val value = when (header) {
                "name", "اسم", "الاسم", "الأسم", "الاسم والنسبة" -> student.name
                "studentId", "id", "الرقم الجامعي" -> student.studentId
                "department", "القسم" -> student.department
                "صورة", "imagePath" -> student.imagePath ?: ""
                else -> ""
            }
            cell.text = value
            cell.setPadding(24, 16, 24, 16)
            cell.textAlignment = View.TEXT_ALIGNMENT_VIEW_START
            cell.gravity = Gravity.RIGHT or Gravity.CENTER_VERTICAL
            cell.setTextColor(ContextCompat.getColor(context, android.R.color.black))
            cell.textSize = 16f
            cell.background = getCellBackground(isHeader)
            if (isHeader) {
                cell.setTypeface(cell.typeface, Typeface.BOLD)
            }
            rowContainer.addView(cell)
        }
        return rowView
    }

    private fun getCellBackground(isHeader: Boolean): GradientDrawable {
        val drawable = GradientDrawable()
        drawable.shape = GradientDrawable.RECTANGLE
        drawable.cornerRadius = 0f
        drawable.setStroke(2, ContextCompat.getColor(context, android.R.color.darker_gray))
        drawable.setColor(
            if (isHeader)
                ContextCompat.getColor(context, android.R.color.holo_blue_dark)
            else
                ContextCompat.getColor(context, android.R.color.white)
        )
        return drawable
    }
} 