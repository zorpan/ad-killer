package com.zorpan.adkiller.ui.settings

import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity
import com.google.android.material.appbar.MaterialToolbar

class SettingsActivity : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val toolbar = MaterialToolbar(this).apply {
            title = "设置"
            navigationIcon = getDrawable(com.zorpan.adkiller.R.drawable.ic_back)
            setNavigationOnClickListener { finish() }
        }
        setContentView(toolbar)
    }
}
