package com.calcora.app.ui

import android.app.Application
import androidx.compose.runtime.*
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.calcora.app.engine.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

data class HistoryItem(val expression:String,val result:String)
class CalcState(app:Application):AndroidViewModel(app) {
    private val prefs=app.getSharedPreferences("calculator",0)
    val session=MathSession()
    var input by mutableStateOf(TextFieldValue(""))
        private set
    var result by mutableStateOf("")
        private set
    var exactResult by mutableStateOf<String?>(null)
        private set
    var error by mutableStateOf<String?>(null)
        private set
    var angle by mutableStateOf(if(prefs.getString("angle","DEG")=="RAD")Angle.RAD else Angle.DEG)
        private set
    var busy by mutableStateOf(false)
        private set
    var history by mutableStateOf(loadHistory())
        private set
    var ans by mutableStateOf(Complex(0.0))
        private set
    var memory by mutableStateOf(Complex(0.0))
        private set
    private var previewJob:Job?=null
    private var committed=false
    private var previewValue:Complex?=null
    fun edit(value:TextFieldValue){
        if(busy||value.text.length>1200)return
        val changed=value.text!=input.text
        input=value
        if(changed){committed=false;error=null;result="";exactResult=null;previewValue=null;preview()}
    }
    private fun preview(){
        previewJob?.cancel()
        if(input.text.isBlank())return
        val expression=input.text;val av=angle;val vars=mapOf("ans" to ans,"mem" to memory)
        previewJob=viewModelScope.launch {
            delay(100)
            try{
                val (value,exact)=withContext(Dispatchers.Default){session.evaluate(expression,av,vars)}
                if(!busy&&input.text==expression&&angle==av&&!committed){
                    result=value.format();exactResult=exact?.takeIf{it!=result};previewValue=value
                }
            }catch(e:CancellationException){throw e}catch(_:Exception){/* Incomplete input is not an error until equals. */}
        }
    }
    fun insert(text:String) {
        if(busy)return
        if(committed){
            val continued=text.startsWith("^")||text in listOf("+","−","-","×","÷","*","/","!","%","²","³")
            if(continued){input=TextFieldValue("ans",TextRange(3))}else{input=TextFieldValue("")}
            committed=false
        }
        val a=input.selection.min;val b=input.selection.max
        if(text==")"&&a==b&&input.text.getOrNull(a)==')'){input=input.copy(selection=TextRange(a+1));return}
        val new=input.text.replaceRange(a,b,text)
        edit(TextFieldValue(new,TextRange(a+text.length)))
    }
    fun template(prefix:String,suffix:String=")") {
        if(busy)return
        if(committed){input=TextFieldValue("");committed=false}
        val a=input.selection.min;val b=input.selection.max
        val selected=input.text.substring(a,b)
        val insertion=prefix+selected+suffix
        edit(TextFieldValue(input.text.replaceRange(a,b,insertion),TextRange(a+prefix.length+selected.length)))
    }
    fun negate(){
        if(busy)return
        val source=if(committed)"ans" else input.text
        committed=false
        val next=when {
            source.isBlank()->"-"
            source=="-"->""
            source.startsWith("-(")&&source.endsWith(")")->source.substring(2,source.length-1)
            source.matches(Regex("-[0-9.]+"))->source.drop(1)
            else->"-($source)"
        }
        edit(TextFieldValue(next,TextRange(next.length)))
    }
    fun moveCursor(delta:Int){
        if(!busy) input=input.copy(selection=TextRange((input.selection.end+delta).coerceIn(0,input.text.length)))
    }
    fun erase(){
        if(busy)return
        committed=false
        val a=input.selection.min;val b=input.selection.max
        if(a==b&&a==0)return
        val start=if(a==b)a-1 else a
        val end=if(a==b&&input.text.getOrNull(start)=='('&&input.text.getOrNull(a)==')')a+1 else b
        edit(TextFieldValue(input.text.removeRange(start,end),TextRange(start)))
    }
    fun clear(){if(!busy){previewJob?.cancel();committed=false;input=TextFieldValue("");result="";exactResult=null;error=null;previewValue=null}}
    fun setAngle(){if(busy)return;angle=if(angle==Angle.DEG)Angle.RAD else Angle.DEG;prefs.edit().putString("angle",angle.name).apply();committed=false;result="";exactResult=null;error=null;previewValue=null;preview()}
    fun recall(item:HistoryItem){clear();edit(TextFieldValue(item.expression,TextRange(item.expression.length)))}
    fun memoryRecall(){insert("mem")}
    fun memoryAdd(){memory+=previewValue?:ans;preview()}
    fun memorySubtract(){memory-=previewValue?:ans;preview()}
    fun memoryClear(){memory=Complex(0.0);preview()}
    fun calculate(){
        if(busy||input.text.isBlank())return
        val expression=input.text;val av=angle;val vars=mapOf("ans" to ans,"mem" to memory)
        previewJob?.cancel();busy=true;error=null
        viewModelScope.launch{
            try {
                val (value,exact)=withContext(Dispatchers.Default){session.evaluate(expression,av,vars)}
                ans=value;result=value.format();exactResult=exact?.takeIf{it!=result};previewValue=value;committed=true
                if(history.firstOrNull()!=HistoryItem(expression,exactResult ?: result)){
                    history=(listOf(HistoryItem(expression,exactResult ?: result))+history).take(100)
                    saveHistory()
                }
            } catch(e:CancellationException){throw e}
            catch(e:Exception){error=e.message?:"Calculation failed";result="";exactResult=null}
            finally{busy=false}
        }
    }
    fun clearHistory(){history=emptyList();saveHistory()}
    private fun loadHistory():List<HistoryItem> = runCatching{
        val a=JSONArray(prefs.getString("history","[]"))
        (0 until a.length()).map{val o=a.getJSONObject(it);HistoryItem(o.getString("expression"),o.getString("result"))}
    }.getOrDefault(emptyList())
    private fun saveHistory(){
        val a=JSONArray();history.forEach{a.put(JSONObject().put("expression",it.expression).put("result",it.result))}
        prefs.edit().putString("history",a.toString()).apply()
    }
}
