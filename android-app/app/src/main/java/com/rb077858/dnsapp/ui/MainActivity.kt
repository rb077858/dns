package com.rb077858.dnsapp.ui

import android.content.Intent
import android.net.VpnService
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.rb077858.dnsapp.vpn.DnsVpnService
import com.rb077858.dnsapp.vpn.UpstreamResolver
import kotlinx.coroutines.delay

class MainActivity : ComponentActivity() {

    private val viewModel: MainViewModel by viewModels()

    private val vpnPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == RESULT_OK) startVpnService()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme {
                Surface(modifier = Modifier.fillMaxSize()) {
                    MainScreen(
                        viewModel = viewModel,
                        onStartVpn = ::requestVpnPermission,
                        onStopVpn = ::stopVpnService,
                    )
                }
            }
        }
    }

    private fun requestVpnPermission() {
        val prepareIntent = VpnService.prepare(this)
        if (prepareIntent != null) {
            vpnPermissionLauncher.launch(prepareIntent)
        } else {
            startVpnService()
        }
    }

    private fun startVpnService() {
        startService(Intent(this, DnsVpnService::class.java))
    }

    private fun stopVpnService() {
        startService(Intent(this, DnsVpnService::class.java).setAction(DnsVpnService.ACTION_STOP))
    }
}

@Composable
private fun MainScreen(
    viewModel: MainViewModel,
    onStartVpn: () -> Unit,
    onStopVpn: () -> Unit,
) {
    val state by viewModel.uiState.collectAsState()
    var activeServerName by remember { mutableStateOf(UpstreamResolver.currentServerName) }

    LaunchedEffect(Unit) {
        while (true) {
            activeServerName = UpstreamResolver.currentServerName
            delay(5_000)
        }
    }

    Column(
        modifier = Modifier.fillMaxSize().padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        when {
            state.email == null -> {
                Text("התחברות עם חשבון Google")
                Button(onClick = viewModel::signIn) { Text("התחבר") }
            }
            state.isAllowed == false -> {
                Text("החשבון ${state.email} אינו מורשה להשתמש באפליקציה.")
                Text("פנה למנהל כדי להוסיף אותך.")
                Button(onClick = viewModel::signOut) { Text("התנתק") }
            }
            else -> {
                Text("מחובר כ-${state.email}")
                Text("שרת פעיל כרגע: ${activeServerName.ifBlank { "טרם נבחר" }}")
                Button(onClick = onStartVpn) { Text("הפעל DNS Switcher") }
                Button(onClick = onStopVpn) { Text("עצור") }
                Button(onClick = viewModel::signOut) { Text("התנתק") }
            }
        }
        state.error?.let { Text(it) }
    }
}
