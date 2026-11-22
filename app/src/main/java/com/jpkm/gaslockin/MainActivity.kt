package com.jpkm.gaslockin

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.lifecycle.viewmodel.compose.viewModel
import com.jpkm.gaslockin.ui.setup.CourseSetupScreen
import com.jpkm.gaslockin.ui.setup.CourseSetupViewModel
import com.jpkm.gaslockin.ui.theme.GasLockInTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            GasLockInTheme {
                val setupViewModel: CourseSetupViewModel = viewModel(
                    factory = CourseSetupViewModel.factory(applicationContext)
                )
                CourseSetupScreen(viewModel = setupViewModel)
            }
        }
    }
}
