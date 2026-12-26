package com.cps.ai

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme {
                Surface(Modifier.fillMaxSize()) { ChatScreen() }
            }
        }
    }
}

@Composable
fun ChatScreen(vm: ChatViewModel = viewModel()) {
    var input by remember { mutableStateOf("") }
    val list = rememberLazyListState()
    val pickModel = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let(vm::importModel)
    }
    val pickDoc = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let(vm::addDocument)
    }

    LaunchedEffect(vm.messages.size) {
        if (vm.messages.isNotEmpty()) list.animateScrollToItem(vm.messages.lastIndex)
    }

    Column(Modifier.safeDrawingPadding().padding(12.dp)) {
        Text("CPS AI", style = MaterialTheme.typography.headlineSmall)
        Text(vm.status, style = MaterialTheme.typography.bodySmall)

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Mode.entries.forEach {
                FilterChip(selected = vm.mode == it, onClick = { vm.mode = it }, label = { Text(it.label) })
            }
        }
        Row {
            if (vm.hasModel) {
                TextButton(onClick = vm::deleteModel, enabled = !vm.busy) { Text("Delete model") }
            } else {
                TextButton(onClick = vm::download, enabled = !vm.busy) { Text("Download model") }
                TextButton(onClick = { pickModel.launch(arrayOf("*/*")) }, enabled = !vm.busy) { Text("Import") }
            }
            TextButton(
                onClick = { pickDoc.launch(arrayOf("application/pdf", "text/*")) },
                enabled = !vm.busy
            ) { Text("Add PDF") }
            TextButton(onClick = vm::clearChat, enabled = !vm.busy) { Text("Clear") }
        }
        vm.docNames.forEach { name ->
            InputChip(
                selected = false,
                onClick = { vm.deleteDocument(name) },
                label = { Text("$name  ✕", maxLines = 1) }
            )
        }

        LazyColumn(Modifier.weight(1f).fillMaxWidth(), state = list) {
            items(vm.messages) { m ->
                Card(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                    Column(Modifier.padding(10.dp)) {
                        Text(if (m.fromUser) "You" else "CPS AI", style = MaterialTheme.typography.labelSmall)
                        SelectionContainer { Text(m.text) }
                    }
                }
            }
        }

        Row {
            OutlinedTextField(
                value = input,
                onValueChange = { input = it },
                modifier = Modifier.weight(1f),
                placeholder = { Text("Ask your question") },
                maxLines = 4
            )
            Button(
                onClick = { vm.send(input.trim()); input = "" },
                enabled = !vm.busy && input.isNotBlank()
            ) { Text("Send") }
        }
    }
}
