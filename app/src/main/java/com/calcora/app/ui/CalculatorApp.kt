package com.calcora.app.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Calculate
import androidx.compose.material.icons.rounded.ShowChart
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Backspace
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel

private enum class Page(val label:String){ CALCULATOR("Calculate"),GRAPH("Graph"),TOOLS("Tools"),HISTORY("History") }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CalculatorApp(state:CalcState=viewModel()){
    var page by rememberSaveable{mutableStateOf(Page.CALCULATOR.name)}
    val current=Page.valueOf(page)
    Scaffold(
        topBar={
            TopAppBar(title={
                Column{
                    Text("Calcora",fontWeight=FontWeight.SemiBold)
                    if(current!=Page.CALCULATOR) Text(current.label,style=MaterialTheme.typography.labelMedium,color=MaterialTheme.colorScheme.onSurfaceVariant)
                }
            },actions={
                if(current==Page.CALCULATOR||current==Page.GRAPH)
                    AssistChip(onClick=state::setAngle,label={Text(state.angle.name)})
                if(current==Page.HISTORY) IconButton(onClick=state::clearHistory){Icon(Icons.Rounded.Delete,"Clear history")}
                Spacer(Modifier.width(12.dp))
            })
        },
        bottomBar={
            NavigationBar{
                Page.entries.forEach{
                    val icon=when(it){Page.CALCULATOR->Icons.Rounded.Calculate;Page.GRAPH->Icons.Rounded.ShowChart;Page.TOOLS->Icons.Rounded.Apps;Page.HISTORY->Icons.Rounded.History}
                    NavigationBarItem(selected=current==it,onClick={page=it.name},icon={Icon(icon,contentDescription=it.label)},label={Text(it.label)})
                }
            }
        }
    ){padding->
        Box(Modifier.fillMaxSize().padding(padding)){
            when(current){
                Page.CALCULATOR->CalculatorScreen(state)
                Page.GRAPH->GraphScreen(state.angle)
                Page.TOOLS->ToolsScreen(state.angle,state){expression->state.clear();state.insert(expression);page=Page.CALCULATOR.name}
                Page.HISTORY->HistoryScreen(state){state.recall(it);page=Page.CALCULATOR.name}
            }
        }
    }
}
@Composable
private fun CalculatorScreen(state:CalcState){
    var advanced by rememberSaveable{mutableStateOf(true)}
    var shift by rememberSaveable{mutableStateOf(false)}
    var decimal by rememberSaveable{mutableStateOf(false)}
    val context=LocalContext.current
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal=16.dp,vertical=8.dp),verticalArrangement=Arrangement.spacedBy(10.dp)){
        Surface(color=MaterialTheme.colorScheme.surfaceVariant,shape=RoundedCornerShape(28.dp),modifier=Modifier.fillMaxWidth()){
            Column(Modifier.padding(16.dp),verticalArrangement=Arrangement.spacedBy(6.dp)){
                OutlinedTextField(
                    value=state.input,onValueChange=state::edit,modifier=Modifier.fillMaxWidth(),
                    placeholder={Text("Enter expression")},
                    textStyle=MaterialTheme.typography.headlineSmall,
                    keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Text),
                    maxLines=3
                )
                Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){
                    Column(Modifier.weight(1f)){
                        val shown=if(decimal) state.result else state.exactResult ?: state.result
                        if(state.busy) LinearProgressIndicator(Modifier.fillMaxWidth())
                        else if(state.error!=null)Text(state.error!!,color=MaterialTheme.colorScheme.error,style=MaterialTheme.typography.bodyMedium)
                        else if(!decimal&&shown.matches(Regex("-?\\d+/\\d+"))){
                            Column(horizontalAlignment=Alignment.CenterHorizontally){
                                Text(shown.substringBefore("/"),style=MaterialTheme.typography.headlineLarge)
                                HorizontalDivider(Modifier.width(80.dp),color=MaterialTheme.colorScheme.onSurface)
                                Text(shown.substringAfter("/"),style=MaterialTheme.typography.headlineLarge)
                            }
                        } else Text(shown.ifBlank{"0"},style=MaterialTheme.typography.displaySmall,fontWeight=FontWeight.Medium)
                        if(!decimal && state.exactResult!=null)Text("≈ ${state.result}",style=MaterialTheme.typography.bodyMedium,color=MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    if(state.result.isNotBlank())IconButton(onClick={copy(context,if(decimal)state.result else state.exactResult?:state.result)}){Icon(Icons.Rounded.ContentCopy,"Copy result")}
                }
            }
        }
        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(8.dp)){
            FilterChip(selected=advanced,onClick={advanced=!advanced},label={Text("Scientific")})
            FilterChip(selected=shift,onClick={shift=!shift},label={Text("2nd")})
            FilterChip(selected=decimal,onClick={decimal=!decimal},label={Text("Decimal")})
        }
        AnimatedVisibility(advanced){
            Column(verticalArrangement=Arrangement.spacedBy(6.dp)){
                KeyRow(listOf(if(shift)"asin" else "sin",if(shift)"acos" else "cos",if(shift)"atan" else "tan",if(shift)"cbrt" else "√","^"),state,small=true,shift=shift)
                KeyRow(listOf("ln","log","π","e","!"),state,small=true,shift=shift)
                KeyRow(listOf("(",")","Ans","M+","MR"),state,small=true,shift=shift)
                KeyRow(listOf(",","i","abs","nCr","nPr"),state,small=true,shift=shift)
            }
        }
        KeyRow(listOf("AC","⌫","%","÷"),state)
        KeyRow(listOf("7","8","9","×"),state)
        KeyRow(listOf("4","5","6","−"),state)
        KeyRow(listOf("1","2","3","+"),state)
        KeyRow(listOf("0",".","(-)","="),state)
    }
}
@Composable
private fun KeyRow(labels:List<String>,state:CalcState,small:Boolean=false,shift:Boolean=false){
    Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(7.dp)){
        labels.forEach{label->
            val main=label=="="
            val action=label in listOf("AC","⌫","%","÷","×","−","+","(-)")
            val colors=when{
                main->ButtonDefaults.buttonColors()
                label=="AC"->ButtonDefaults.filledTonalButtonColors(containerColor=MaterialTheme.colorScheme.errorContainer,contentColor=MaterialTheme.colorScheme.onErrorContainer)
                action->ButtonDefaults.filledTonalButtonColors(containerColor=MaterialTheme.colorScheme.secondaryContainer,contentColor=MaterialTheme.colorScheme.onSecondaryContainer)
                small->ButtonDefaults.filledTonalButtonColors(containerColor=MaterialTheme.colorScheme.surfaceVariant,contentColor=MaterialTheme.colorScheme.onSurfaceVariant)
                else->ButtonDefaults.filledTonalButtonColors()
            }
            Button(onClick={
                when(label){
                    "="->state.calculate();"AC"->state.clear();"⌫"->state.erase();"Ans"->state.insert("ans")
                    "M+"->state.memoryAdd();"MR"->if(shift)state.memoryClear() else state.memoryRecall()
                    "(-)"->state.insert("-");"√"->state.insert("sqrt(")
                    "nCr"->state.insert("ncr(");"nPr"->state.insert("npr(")
                    "sin","cos","tan","asin","acos","atan","cbrt","ln","log","abs"->state.insert("$label(")
                    else->state.insert(label)
                }
            },modifier=Modifier.weight(1f).height(if(small)45.dp else 61.dp),shape=RoundedCornerShape(if(small)15.dp else 22.dp),
                colors=colors,contentPadding=PaddingValues(0.dp),enabled=!state.busy){
                if(label=="⌫")Icon(Icons.Rounded.Backspace,"Backspace")
                else Text(if(label=="MR"&&shift)"MC" else label,fontSize=if(small)14.sp else 24.sp,fontWeight=FontWeight.Medium,maxLines=1)
            }
        }
    }
}
@Composable
private fun HistoryScreen(state:CalcState,onRecall:(HistoryItem)->Unit){
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),verticalArrangement=Arrangement.spacedBy(8.dp)){
        if(state.history.isEmpty())Text("Your calculations will appear here.",color=MaterialTheme.colorScheme.onSurfaceVariant)
        state.history.forEach{item->
            ElevatedCard(onClick={onRecall(item)},modifier=Modifier.fillMaxWidth()){
                Column(Modifier.padding(16.dp)){
                    Text(item.expression,style=MaterialTheme.typography.bodyLarge)
                    Text(item.result,style=MaterialTheme.typography.headlineSmall,color=MaterialTheme.colorScheme.primary)
                }
            }
        }
    }
}
internal fun copy(context:Context,text:String){
    val manager=context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    manager.setPrimaryClip(ClipData.newPlainText("Calcora result",text))
}
