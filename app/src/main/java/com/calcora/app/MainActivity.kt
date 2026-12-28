package com.calcora.app

import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import com.calcora.app.ui.CalculatorApp

class MainActivity: ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent { CalcoraTheme { CalculatorApp() } }
    }
}
private val fallbackLight=lightColorScheme(
    primary=Color(0xFF416721),onPrimary=Color.White,
    primaryContainer=Color(0xFFC1F29A),onPrimaryContainer=Color(0xFF122D00),
    secondary=Color(0xFF536348),secondaryContainer=Color(0xFFD7E8C9),
    tertiary=Color(0xFF386666),surface=Color(0xFFF9FAF2),background=Color(0xFFF9FAF2)
)
private val fallbackDark=darkColorScheme(
    primary=Color(0xFFA5D682),onPrimary=Color(0xFF20360E),
    primaryContainer=Color(0xFF304F1B),onPrimaryContainer=Color(0xFFC1F29A),
    secondary=Color(0xFFBACCAE),secondaryContainer=Color(0xFF3B4932),
    tertiary=Color(0xFFA1CECE),surface=Color(0xFF13170F),background=Color(0xFF13170F)
)
@Composable
fun CalcoraTheme(content:@Composable ()->Unit){
    val context=LocalContext.current
    val dark=isSystemInDarkTheme()
    val scheme=if(Build.VERSION.SDK_INT>=Build.VERSION_CODES.S) {
        if(dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
    } else if(dark) fallbackDark else fallbackLight
    MaterialTheme(colorScheme=scheme,content=content)
}
