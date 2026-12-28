package com.calcora.app.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import kotlinx.coroutines.launch

private enum class Page(val label:String,val icon:androidx.compose.ui.graphics.vector.ImageVector){
    CALCULATOR("Calculate",Icons.Rounded.Calculate),GRAPH("Graph",Icons.Rounded.ShowChart),
    TOOLS("Tools",Icons.Rounded.Apps),HISTORY("History",Icons.Rounded.History)
}

@Composable
fun CalculatorApp(state:CalcState=viewModel()){
    var page by rememberSaveable{mutableStateOf(Page.CALCULATOR.name)}
    val current=Page.valueOf(page)
    val holder=rememberSaveableStateHolder()
    val keyboard=LocalSoftwareKeyboardController.current
    val keyboardOpen=WindowInsets.ime.getBottom(LocalDensity.current)>0
    val drawerState=rememberDrawerState(DrawerValue.Closed)
    val scope=rememberCoroutineScope()

    ModalNavigationDrawer(
        drawerState=drawerState,
        // Open explicitly, but allow swipe/scrim dismissal without stealing graph panning.
        gesturesEnabled=drawerState.isOpen,
        drawerContent={
            ModalDrawerSheet(modifier=Modifier.width(280.dp)){
                Row(Modifier.fillMaxWidth().padding(start=22.dp,end=8.dp,top=14.dp,bottom=12.dp),
                    verticalAlignment=Alignment.CenterVertically){
                    Text("Calcora",style=MaterialTheme.typography.headlineSmall,fontWeight=FontWeight.SemiBold,
                        modifier=Modifier.weight(1f))
                    IconButton(onClick={scope.launch{drawerState.close()}}){
                        Icon(Icons.Rounded.Close,"Close navigation menu")
                    }
                }
                Page.entries.forEach{item->
                    NavigationDrawerItem(
                        label={Text(item.label)},
                        selected=current==item,
                        icon={Icon(item.icon,contentDescription=null)},
                        onClick={
                            keyboard?.hide()
                            page=item.name
                            scope.launch{drawerState.close()}
                        },
                        modifier=Modifier.padding(horizontal=12.dp,vertical=3.dp).testTag("nav:${item.name}")
                    )
                }
            }
        }
    ){
        Scaffold(
            containerColor=MaterialTheme.colorScheme.surface,
            topBar={
                Surface(color=MaterialTheme.colorScheme.surface){
                    Row(Modifier.statusBarsPadding().height(52.dp).fillMaxWidth().padding(start=4.dp,end=16.dp),
                        verticalAlignment=Alignment.CenterVertically){
                        IconButton(onClick={keyboard?.hide();scope.launch{drawerState.open()}}){
                            Icon(Icons.Rounded.Menu,"Open navigation menu")
                        }
                        Text(if(current==Page.CALCULATOR)"Calcora" else current.label,
                            style=MaterialTheme.typography.headlineSmall,fontWeight=FontWeight.SemiBold)
                        Spacer(Modifier.weight(1f))
                        if(current==Page.CALCULATOR)SmallControl(state.angle.name,onClick=state::setAngle,active=true)
                        if(current==Page.HISTORY&&state.history.isNotEmpty())IconButton(onClick=state::clearHistory){Icon(Icons.Rounded.DeleteOutline,"Clear history")}
                    }
                }
            }
        ){padding->
            Box(Modifier.fillMaxSize().padding(padding).imePadding()){
                holder.SaveableStateProvider(page){
                    when(current){
                        Page.CALCULATOR->CalculatorScreen(state,keyboardOpen)
                        Page.GRAPH->GraphScreen(state.angle)
                        Page.TOOLS->ToolsScreen(state.angle,state){expression->state.clear();state.insert(expression);page=Page.CALCULATOR.name}
                        Page.HISTORY->HistoryScreen(state){state.recall(it);page=Page.CALCULATOR.name}
                    }
                }
            }
        }
    }
    BackHandler(enabled=drawerState.isOpen){scope.launch{drawerState.close()}}
}

@Composable
internal fun SmallControl(label:String,onClick:()->Unit,active:Boolean=false,modifier:Modifier=Modifier){
    Box(modifier.height(34.dp).clip(RoundedCornerShape(12.dp)).background(if(active)MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceContainerLow)
        .clickable(role=Role.Button,onClick=onClick).padding(horizontal=11.dp),contentAlignment=Alignment.Center){
        Text(label,fontSize=12.sp,fontWeight=FontWeight.SemiBold,color=if(active)MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,maxLines=1)
    }
}

@Composable
private fun CalculatorScreen(state:CalcState,keyboardOpen:Boolean){
    var advanced by rememberSaveable{mutableStateOf(true)}
    var shift by rememberSaveable{mutableStateOf(0)}
    var decimal by rememberSaveable{mutableStateOf(false)}
    val focus=remember{FocusRequester()}
    val keyboard=LocalSoftwareKeyboardController.current
    var keyboardEditor by rememberSaveable{mutableStateOf(false)}
    if(keyboardEditor) ExpressionEditor(state.input.text,{draft->
        state.edit(androidx.compose.ui.text.input.TextFieldValue(draft,TextRange(draft.length)))
        keyboardEditor=false
    },{keyboardEditor=false})
    val toggleKeyboard:()->Unit={keyboardEditor=true}
    BoxWithConstraints(Modifier.fillMaxSize().padding(start=10.dp,end=10.dp,bottom=8.dp)){
        val wide=maxWidth>maxHeight*1.25f && !keyboardOpen
        val compact=maxHeight<520.dp
        if(wide){
            Row(Modifier.fillMaxSize(),horizontalArrangement=Arrangement.spacedBy(12.dp)){
                Column(Modifier.weight(.86f).fillMaxHeight(),verticalArrangement=Arrangement.spacedBy(6.dp)){
                    Display(state,decimal,focus,Modifier.weight(1f),compact=true)
                    Controls(advanced,{advanced=!advanced},shift,{shift=(shift+1)%3},decimal,{decimal=!decimal},toggleKeyboard,state)
                }
                Keypad(state,advanced,shift,Modifier.weight(1.5f).fillMaxHeight(),compact,wide=true)
            }
        }else{
            Column(Modifier.fillMaxSize(),verticalArrangement=Arrangement.spacedBy(if(compact)4.dp else 7.dp)){
                Display(state,decimal,focus,Modifier.weight(if(keyboardOpen)1f else if(advanced)2.65f else 3.3f),compact)
                Controls(advanced,{advanced=!advanced},shift,{shift=(shift+1)%3},decimal,{decimal=!decimal},toggleKeyboard,state)
                if(!keyboardOpen) Keypad(state,advanced,shift,Modifier.weight(if(advanced)7.65f else 5f),compact,wide=false)
                else Button(onClick={state.calculate();keyboard?.hide()},modifier=Modifier.fillMaxWidth()){Text("Evaluate")}
            }
        }
    }
}
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun Display(state:CalcState,decimal:Boolean,focus:FocusRequester,modifier:Modifier,compact:Boolean){
    val colors=MaterialTheme.colorScheme
    val context=LocalContext.current
    val shown=if(decimal)state.result else state.exactResult?:state.result
    Column(modifier.fillMaxWidth().clip(RoundedCornerShape(21.dp)).background(colors.surfaceContainerLow).padding(horizontal=16.dp,vertical=if(compact)7.dp else 12.dp),
        verticalArrangement=Arrangement.SpaceBetween){
        Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){
            if(state.memory.re!=0.0||state.memory.im!=0.0)Text("M",style=MaterialTheme.typography.labelSmall,color=colors.primary)
            Spacer(Modifier.weight(1f))
            if(shown.isNotBlank()) Box(Modifier.size(28.dp).clip(CircleShape).clickable(role=Role.Button){copy(context,shown)},contentAlignment=Alignment.Center){
                Icon(Icons.Rounded.ContentCopy,"Copy result",Modifier.size(16.dp),tint=colors.onSurfaceVariant)
            }else Spacer(Modifier.height(28.dp))
        }
        BasicTextField(value=state.input,onValueChange=state::edit,
            modifier=Modifier.fillMaxWidth().focusRequester(focus).testTag("expression"),
            textStyle=MaterialTheme.typography.headlineMedium.copy(color=colors.onSurface,textAlign=TextAlign.End,fontSize=if(compact)25.sp else 31.sp,fontWeight=FontWeight.Normal),
            cursorBrush=SolidColor(colors.primary),readOnly=true,keyboardOptions=KeyboardOptions(showKeyboardOnFocus=false),
            minLines=1,maxLines=2,
            decorationBox={inner->
                Box(Modifier.fillMaxWidth(),contentAlignment=Alignment.CenterEnd){
                    if(state.input.text.isEmpty())Text("0",fontSize=if(compact)25.sp else 31.sp,color=colors.onSurfaceVariant.copy(alpha=.55f))
                    inner()
                }
            })
        if(state.busy) LinearProgressIndicator(Modifier.fillMaxWidth())
        else if(state.error!=null) Text(state.error!!,fontSize=13.sp,color=colors.error,maxLines=2,overflow=TextOverflow.Ellipsis,modifier=Modifier.fillMaxWidth(),textAlign=TextAlign.End)
        else {
            val resultText=if(shown.isNotBlank())"=  $shown" else " "
            Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.End){
                Text(resultText,modifier=Modifier.horizontalScroll(rememberScrollState(),reverseScrolling=true).testTag("result"),fontSize=if(compact)26.sp else 34.sp,
                    fontWeight=FontWeight.SemiBold,maxLines=1,color=colors.primary)
            }
        }
    }
}
@Composable
@OptIn(ExperimentalFoundationApi::class)
private fun ExpressionEditor(initial:String,onApply:(String)->Unit,onDismiss:()->Unit){
    var draft by rememberSaveable{mutableStateOf(initial)}
    val requester=remember{FocusRequester()}
    val keyboard=LocalSoftwareKeyboardController.current
    AlertDialog(
        onDismissRequest=onDismiss,
        title={Text("Edit expression")},
        text={
            OutlinedTextField(draft,{draft=it.take(1200)},modifier=Modifier.fillMaxWidth().focusRequester(requester).testTag("expression-editor"),
                label={Text("Expression")},minLines=2,maxLines=4,keyboardOptions=KeyboardOptions(showKeyboardOnFocus=true))
            LaunchedEffect(Unit){
                kotlinx.coroutines.delay(100)
                requester.requestFocus()
                kotlinx.coroutines.delay(100)
                keyboard?.show()
            }
        },
        confirmButton={Button(onClick={keyboard?.hide();onApply(draft)}){Text("Apply")}},
        dismissButton={TextButton(onClick={keyboard?.hide();onDismiss()}){Text("Cancel")}}
    )
}
@Composable
private fun Controls(advanced:Boolean,onAdvanced:()->Unit,shift:Int,onShift:()->Unit,decimal:Boolean,onDecimal:()->Unit,onKeyboard:()->Unit,state:CalcState){
    Row(Modifier.fillMaxWidth().padding(horizontal=2.dp),horizontalArrangement=Arrangement.spacedBy(5.dp),verticalAlignment=Alignment.CenterVertically){
        SmallControl(if(advanced)"Sci" else "Basic",onAdvanced,advanced)
        if(advanced) SmallControl(listOf("2nd","2nd ✓","More")[shift],onShift,shift>0)
        SmallControl(if(decimal)"≈" else "a/b",onDecimal,decimal)
        Spacer(Modifier.weight(1f))
        listOf(Triple(Icons.Rounded.ChevronLeft,"Move cursor left",{state.moveCursor(-1)}),Triple(Icons.Rounded.ChevronRight,"Move cursor right",{state.moveCursor(1)}),Triple(Icons.Rounded.Keyboard,"System keyboard",onKeyboard)).forEach{(icon,description,action)->
            Box(Modifier.size(34.dp).clip(RoundedCornerShape(8.dp)).clickable(role=Role.Button,onClick=action),contentAlignment=Alignment.Center){
                Icon(icon,description,Modifier.size(21.dp),tint=MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}
private val basicKeys=listOf(listOf("AC","⌫","%","÷"),listOf("7","8","9","×"),listOf("4","5","6","−"),listOf("1","2","3","+"),listOf("0",".","±","="))
private val scientificKeys=listOf(
    listOf(listOf("sin","cos","tan","√","xʸ"),listOf("ln","log","π","e","x²"),listOf("(",")","Ans",",","M+")),
    listOf(listOf("asin","acos","atan","∛","x⁻¹"),listOf("sinh","cosh","tanh","exp","!"),listOf("abs","i","nCr","nPr","MR")),
    listOf(listOf("gcd","lcm","mod","floor","ceil"),listOf("re","im","arg","conj","γ"),listOf("(",")",",","M−","MC"))
)
@Composable
private fun Keypad(state:CalcState,advanced:Boolean,shift:Int,modifier:Modifier,compact:Boolean,wide:Boolean){
    val gap=if(compact)4.dp else 6.dp
    if(wide&&advanced){
        Row(modifier,horizontalArrangement=Arrangement.spacedBy(gap)){
            Column(Modifier.weight(1.15f).fillMaxHeight(),verticalArrangement=Arrangement.spacedBy(gap)){
                scientificKeys[shift].forEach{KeyRow(it,state,Modifier.weight(1f),true,compact)}
            }
            Column(Modifier.weight(1f).fillMaxHeight(),verticalArrangement=Arrangement.spacedBy(gap)){
                basicKeys.forEach{KeyRow(it,state,Modifier.weight(1f),false,compact)}
            }
        }
    }else Column(modifier,verticalArrangement=Arrangement.spacedBy(gap)){
        if(advanced)scientificKeys[shift].forEach{KeyRow(it,state,Modifier.weight(.76f),true,compact)}
        basicKeys.forEach{KeyRow(it,state,Modifier.weight(1f),false,compact)}
    }
}
@Composable
private fun KeyRow(labels:List<String>,state:CalcState,modifier:Modifier,small:Boolean,compact:Boolean){
    val colors=MaterialTheme.colorScheme
    Row(modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(if(compact)4.dp else 6.dp)){
        labels.forEach{label->
            val action=label in listOf("÷","×","−","+","%","±")
            val background=when{label=="="->colors.primary;label=="AC"->colors.tertiaryContainer;label=="⌫"->colors.secondaryContainer;action->colors.primaryContainer;small->colors.surfaceContainer;else->colors.surfaceContainerHigh}
            val foreground=when{label=="="->colors.onPrimary;label=="AC"->colors.onTertiaryContainer;label=="⌫"->colors.onSecondaryContainer;action->colors.onPrimaryContainer;small->colors.onSurfaceVariant;else->colors.onSurface}
            Box(Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(if(small)12.dp else 18.dp)).background(background)
                .clickable(enabled=!state.busy,role=Role.Button){pressKey(label,state)}
                .testTag("key:$label"),contentAlignment=Alignment.Center){
                if(label=="⌫")Icon(Icons.Rounded.Backspace,"Backspace",Modifier.size(if(compact)18.dp else 23.dp),tint=foreground)
                else Text(label,fontSize=if(small)if(compact)12.sp else 15.sp else if(compact)22.sp else 26.sp,
                    fontWeight=if(label=="="||label=="AC")FontWeight.SemiBold else FontWeight.Medium,maxLines=1,color=foreground)
            }
        }
    }
}
private fun pressKey(label:String,state:CalcState){
    when(label){
        "="->state.calculate()
        "AC"->state.clear()
        "⌫"->state.erase()
        "Ans"->state.insert("ans")
        "M+"->state.memoryAdd()
        "M−"->state.memorySubtract()
        "MR"->state.memoryRecall()
        "MC"->state.memoryClear()
        "±"->state.negate()
        "√"->state.template("sqrt(")
        "∛"->state.template("cbrt(")
        "xʸ"->state.insert("^")
        "x²"->state.insert("^2")
        "x⁻¹"->state.insert("^(-1)")
        "("->state.template("(")
        "nCr"->state.template("ncr(")
        "nPr"->state.template("npr(")
        "γ"->state.template("gamma(")
        "sin","cos","tan","asin","acos","atan","sinh","cosh","tanh","exp","ln","log","abs","gcd","lcm","mod","floor","ceil","re","im","arg","conj"->state.template("$label(")
        else->state.insert(label)
    }
}
@Composable
private fun HistoryScreen(state:CalcState,onRecall:(HistoryItem)->Unit){
    val context=LocalContext.current
    if(state.history.isEmpty())Box(Modifier.fillMaxSize(),contentAlignment=Alignment.Center){
        Column(horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.spacedBy(10.dp)){
            Icon(Icons.Rounded.History,null,Modifier.size(44.dp),tint=MaterialTheme.colorScheme.outline)
            Text("No calculations yet",style=MaterialTheme.typography.titleMedium)
            Text("Your completed calculations appear here.",color=MaterialTheme.colorScheme.onSurfaceVariant,style=MaterialTheme.typography.bodySmall)
        }
    }else LazyColumn(contentPadding=PaddingValues(12.dp),verticalArrangement=Arrangement.spacedBy(8.dp)){
        items(state.history){item->
            Surface(onClick={onRecall(item)},shape=RoundedCornerShape(18.dp),color=MaterialTheme.colorScheme.surfaceContainerLow,modifier=Modifier.fillMaxWidth()){
                Row(Modifier.padding(start=16.dp,end=5.dp,top=14.dp,bottom=14.dp),verticalAlignment=Alignment.CenterVertically){
                    Column(Modifier.weight(1f)){
                        Text(item.expression,style=MaterialTheme.typography.bodyLarge,maxLines=3,overflow=TextOverflow.Ellipsis)
                        Text("= "+item.result,style=MaterialTheme.typography.titleLarge,color=MaterialTheme.colorScheme.primary,maxLines=2)
                    }
                    IconButton(onClick={copy(context,item.result)}){Icon(Icons.Rounded.ContentCopy,"Copy result")}
                }
            }
        }
    }
}
internal fun copy(context:Context,text:String){
    val manager=context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    manager.setPrimaryClip(ClipData.newPlainText("Calcora result",text))
}
