package ru.tekhnar.app

import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.compose.setContent
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.room.Room
import ru.tekhnar.app.data.TechnarDatabase
import ru.tekhnar.app.data.TechnarRepository
import ru.tekhnar.app.storage.SharedFolderBackup
import ru.tekhnar.app.ui.TechnarApp

class MainActivity : ComponentActivity() {
    private lateinit var backup: SharedFolderBackup
    private lateinit var repository: TechnarRepository
    private lateinit var folderPicker: ActivityResultLauncher<Uri?>

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val database = Room.databaseBuilder(
            applicationContext,
            TechnarDatabase::class.java,
            "technar.db"
        ).build()

        repository = TechnarRepository(database.technarDao())
        backup = SharedFolderBackup(applicationContext)

        folderPicker = registerForActivityResult(
            ActivityResultContracts.OpenDocumentTree()
        ) { uri ->
            if (uri != null) {
                backup.persistFolder(uri)
                setContent {
                    MaterialTheme(colorScheme = darkColorScheme()) {
                        TechnarApp(
                            repository = repository,
                            backup = backup,
                            onChooseFolder = { folderPicker.launch(null) }
                        )
                    }
                }
            }
        }

        setContent {
            MaterialTheme(colorScheme = darkColorScheme()) {
                TechnarApp(
                    repository = repository,
                    backup = backup,
                    onChooseFolder = { folderPicker.launch(null) }
                )
            }
        }
    }
}
