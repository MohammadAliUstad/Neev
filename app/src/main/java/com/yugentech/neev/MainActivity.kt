package com.yugentech.neev

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.yugentech.neev.ui.AppNavHost
import com.yugentech.neev.ui.theme.NeevTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent { NeevTheme { AppNavHost() } }
    }
}
