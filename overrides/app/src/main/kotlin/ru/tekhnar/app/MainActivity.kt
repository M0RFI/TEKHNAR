package ru.tekhnar.app

import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.room.Room
import ru.tekhnar.app.data.TechnarDatabase
import ru.tekhnar.app.data.TechnarRepository
import ru.tekhnar.app.storage.SharedFolderBackup
import ru.tekhnar.app.ui.TechnarApp
import ru.tekhnar.app.voice.VoiceAssistantDialog

class MainActivity : ComponentActivity() {
    private lateinit var backup: SharedFolderBackup
    private lateinit var repository: TechnarRepository
    private lateinit var folderPicker: ActivityResultLauncher<Uri?>

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        folderPicker = registerForActivityResult(
            ActivityResultContracts.OpenDocumentTree()
        ) { uri ->
            if (uri != null) backup.persistFolder(uri)
        }

        val database = Room.databaseBuilder(
            applicationContext,
            TechnarDatabase::class.java,
            "technar.db"
        ).build()
        repository = TechnarRepository(database.technarDao())
        backup = SharedFolderBackup(applicationContext)

        setContent {
            MaterialTheme(colorScheme = darkColorScheme()) {
                var showVoice by remember { mutableStateOf(false) }
                Box(Modifier.fillMaxSize()) {
                    TechnarApp(
                        repository = repository,
                        backup = backup,
                        onChooseFolder = { folderPicker.launch(null) }
                    )
                    FloatingActionButton(
                        onClick = { showVoice = true },
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(end = 16.dp, bottom = 92.dp)
                    ) {
                        Icon(Icons.Default.Mic, contentDescription = "Голосовой помощник")
                    }
                    if (showVoice) {
                        VoiceAssistantDialog(onDismiss = { showVoice = false })
                    }
                }
            }
        }
    }
}
