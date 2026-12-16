package com.example

import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.fragment.app.FragmentActivity
import com.walletto.mt.WallettoApp
import com.walletto.mt.WallettoApplication
import com.walletto.mt.presentation.WallettoViewModel

class MainActivity : FragmentActivity() {

    private val viewModel: WallettoViewModel by viewModels {
        WallettoViewModel.factory((application as WallettoApplication).container)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            WallettoApp(viewModel = viewModel)
        }
    }

    override fun onResume() {
        super.onResume()
        viewModel.checkPendingGoogleSignIn()
    }

    override fun onStop() {
        super.onStop()
        viewModel.lockAppIfNeeded()
    }
}
