package com.calcora.app.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions

@Composable
fun ScanTool(onUseExpression:(String)->Unit){
    val context=LocalContext.current
    val recognizer=remember{TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)}
    DisposableEffect(recognizer){onDispose{recognizer.close()}}
    var result by rememberSaveable{mutableStateOf("")}
    var status by remember{mutableStateOf("")}
    var busy by remember{mutableStateOf(false)}
    fun recognize(image:InputImage){
        busy=true;status="Recognizing text on device…"
        recognizer.process(image).addOnSuccessListener{
            result=it.text
            status=if(result.isBlank())"No recognizable text found." else "Review and correct the expression before calculating."
            busy=false
        }.addOnFailureListener{
            status=it.message?:"Text recognition failed";busy=false
        }
    }
    val picker=rememberLauncherForActivityResult(ActivityResultContracts.GetContent()){uri->
        if(uri!=null)runCatching{recognize(InputImage.fromFilePath(context,uri))}.onFailure{status=it.message?:"Could not open image";busy=false}
    }
    val camera=rememberLauncherForActivityResult(ActivityResultContracts.TakePicturePreview()){bitmap->if(bitmap!=null)recognize(InputImage.fromBitmap(bitmap,0))}
    Text("Scan an expression",style=MaterialTheme.typography.headlineMedium)
    Text("On-device text recognition for clear printed expressions. Complex typeset fractions and handwritten math may require manual correction.",style=MaterialTheme.typography.bodyMedium)
    Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){
        Button(onClick={picker.launch("image/*")},enabled=!busy){Text("Choose image")}
        OutlinedButton(onClick={runCatching{camera.launch(null)}.onFailure{status="No camera application available"}},enabled=!busy){Text("Take photo")}
    }
    if(busy)LinearProgressIndicator(Modifier.fillMaxWidth())
    if(status.isNotBlank())Text(status,style=MaterialTheme.typography.bodyMedium)
    Field(result,{result=it},"Recognized expression",lines=5)
    Button(onClick={onUseExpression(result.replace("\n"," ").trim())},enabled=result.isNotBlank(),modifier=Modifier.fillMaxWidth()){Text("Use in calculator")}
}
