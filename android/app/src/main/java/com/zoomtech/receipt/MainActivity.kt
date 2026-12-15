package com.zoomtech.receipt

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.LaunchedEffect
import com.zoomtech.receipt.ui.MainViewModel
import com.zoomtech.receipt.ui.ReceiptScreen
import com.zoomtech.receipt.ui.ReceiptTheme

class MainActivity : ComponentActivity() {

    private val viewModel: MainViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // 다크 화면에 맞춰 상태바·내비게이션 바 아이콘을 밝게 표시한다.
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
        )
        setContent {
            val darkTheme = viewModel.darkTheme
            // 테마가 바뀌면 상태바·내비게이션 바 아이콘 밝기도 함께 바꾼다.
            LaunchedEffect(darkTheme) {
                val iconStyle = if (darkTheme) {
                    SystemBarStyle.dark(Color.TRANSPARENT)
                } else {
                    SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
                }
                enableEdgeToEdge(
                    statusBarStyle = iconStyle,
                    navigationBarStyle = iconStyle,
                )
            }
            ReceiptTheme(darkTheme = darkTheme) {
                ReceiptScreen(viewModel)
            }
        }
    }
}
