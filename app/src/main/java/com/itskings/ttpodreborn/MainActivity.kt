package com.befoog.music

import android.os.Bundle
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity

class MainActivity : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val tv = TextView(this)
        tv.text = "BEFOOG TEST - IF YOU SEE THIS, APP NO DEY CRASH"
        tv.textSize = 24f
        tv.setPadding(40, 100, 40, 40)
        setContentView(tv)
    }
}
