package com.calcora.app.ui

import android.app.Application
import androidx.compose.runtime.*
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.calcora.app.engine.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

data class HistoryItem(val expression:String,val result:String)
class CalcState(app:Application):AndroidViewModel(app) {
    private val prefs=app.getSharedPreferences("calculator",0)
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
    fun edit(value:TextFieldValue){if(!busy&&value.text.length<=1200){input=value;error=null;result="";exactResult=null}}
    fun insert(text:String) {
        if(busy)return
        val a=input.selection.min;val b=input.selection.max
        val new=input.text.replaceRange(a,b,text)
        if(new.length<=1200)edit(TextFieldValue(new,TextRange(a+text.length)))
    }
    fun erase(){
        val a=input.selection.min;val b=input.selection.max
        if(a==b&&a==0)return
        val start=if(a==b)a-1 else a
        edit(TextFieldValue(input.text.removeRange(start,b),TextRange(start)))
    }
    fun clear(){edit(TextFieldValue(""))}
    fun setAngle(){angle=if(angle==Angle.DEG)Angle.RAD else Angle.DEG;prefs.edit().putString("angle",angle.name).apply()}
    fun recall(item:HistoryItem){edit(TextFieldValue(item.expression,TextRange(item.expression.length)))}
    fun memoryRecall(){insert("mem")}
    fun memoryAdd(){memory=memory+ans}
    fun memoryClear(){memory=Complex(0.0)}
    fun calculate(){
        if(busy||input.text.isBlank())return
        val expression=input.text;val av=angle;val vars=mapOf("ans" to ans,"mem" to memory)
        busy=true;error=null
        viewModelScope.launch{
            try {
                val (value,exact)=withContext(Dispatchers.Default){
                    val e=Parser(expression).parse()
                    val r=e.exact()
                    val c=e.eval(vars,av)
                    c.format() // reject undefined results
                    c to r?.toString()
                }
                ans=value;result=value.format();exactResult=exact?.takeIf{it!=result}
                history=(listOf(HistoryItem(expression,exactResult ?: result))+history).take(100)
                saveHistory()
            } catch(e:Exception){error=e.message?:"Calculation failed";result="";exactResult=null}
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
