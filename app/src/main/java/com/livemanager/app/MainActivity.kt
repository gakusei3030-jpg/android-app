package com.livemanager.app

import android.app.Activity
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

class MainActivity : Activity() {
    private lateinit var database: LiveManagerDatabase
    private lateinit var categories: CategoryRepository
    private lateinit var listContainer: LinearLayout
    private lateinit var status: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        database = LiveManagerDatabase(this)
        categories = CategoryRepository(database)
        showCategoryScreen()
        refreshCategories()
    }

    private fun showCategoryScreen() {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(24), dp(20), dp(20))
            layoutDirection = View.LAYOUT_DIRECTION_RTL
        }

        root.addView(TextView(this).apply {
            text = "Live Manager"
            textSize = 26f
            gravity = Gravity.RIGHT
        })
        root.addView(TextView(this).apply {
            text = "التصنيفات"
            textSize = 20f
            setPadding(0, dp(20), 0, dp(10))
        })

        val input = EditText(this).apply {
            hint = "اسم التصنيف"
            textDirection = View.TEXT_DIRECTION_RTL
            setSingleLine(true)
        }
        root.addView(input, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT
        ))

        root.addView(Button(this).apply {
            text = "إضافة تصنيف"
            setOnClickListener {
                runCatching { categories.create(input.text.toString()) }
                    .onSuccess {
                        input.text.clear()
                        status.text = "تمت إضافة التصنيف"
                        refreshCategories()
                    }
                    .onFailure { status.text = it.message ?: "تعذرت إضافة التصنيف" }
            }
        })

        status = TextView(this).apply {
            textSize = 14f
            setPadding(0, dp(6), 0, dp(8))
        }
        root.addView(status)

        val scroll = ScrollView(this)
        listContainer = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        scroll.addView(listContainer)
        root.addView(scroll, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            0,
            1f
        ))
        setContentView(root)
    }

    private fun refreshCategories() {
        listContainer.removeAllViews()
        val active = categories.listActive()
        if (active.isEmpty()) {
            listContainer.addView(TextView(this).apply {
                text = "لا توجد تصنيفات بعد"
                textSize = 16f
                setPadding(0, dp(16), 0, dp(8))
            })
            return
        }

        active.forEach { category ->
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                layoutDirection = View.LAYOUT_DIRECTION_RTL
            }
            row.addView(TextView(this).apply {
                text = category.name
                textSize = 17f
                setPadding(dp(4), dp(10), dp(4), dp(10))
            }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            row.addView(Button(this).apply {
                text = "أرشفة"
                setOnClickListener {
                    if (categories.archive(category.id)) {
                        status.text = "أُرشف التصنيف مع الحفاظ على سجله"
                        refreshCategories()
                    }
                }
            })
            listContainer.addView(row)
        }
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    override fun onDestroy() {
        if (::database.isInitialized) database.close()
        super.onDestroy()
    }
}
