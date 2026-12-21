package com.livemanager.app

import android.app.Activity
import android.os.Bundle
import android.view.Gravity
import android.widget.TextView

class MainActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val databaseStatus = runCatching {
            LiveManagerDatabase(this).readableDatabase.close()
            "قاعدة البيانات جاهزة محليًا"
        }.getOrElse {
            "تعذّر فتح قاعدة البيانات"
        }

        setContentView(TextView(this).apply {
            text = "Live Manager\n\n$databaseStatus"
            textSize = 22f
            gravity = Gravity.CENTER
            textDirection = TextView.TEXT_DIRECTION_RTL
            contentDescription = "Live Manager — $databaseStatus"
        })
    }
}
