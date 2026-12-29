package com.calcora.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.calcora.app.engine.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.*

private fun example(kind:GraphKind)=when(kind){
    GraphKind.CARTESIAN->"sin(x), or y = x^2"
    GraphKind.PARAMETRIC->"cos(t), sin(t)"
    GraphKind.POLAR->"2*cos(3*t)"
    GraphKind.IMPLICIT->"x^2+y^2=9 or y>=x^2"
    GraphKind.POINTS->"1,2; 2,4; 3,9"
    GraphKind.SURFACE->"sin(sqrt(x^2+y^2))"
}
private fun graphError(text:String,doc:GraphDocument):String?{
    if(text.isBlank())return null
    return runCatching{
        when(doc.kind){
            GraphKind.CARTESIAN->cartesianFunction(text,doc)
            GraphKind.PARAMETRIC->parameterFunctions(text,doc)
            GraphKind.POLAR->polarFunction(text,doc)
            GraphKind.IMPLICIT->compileImplicit(text,doc)
            GraphKind.POINTS->parseGraphPoints(text)
            GraphKind.SURFACE->surfaceFunction(text,doc)
        }
    }.exceptionOrNull()?.message
}
@Composable
internal fun GraphEditorDialog(doc:GraphDocument,colors:List<Color>,errors:List<Pair<Int,String>>,onApply:(GraphDocument)->Unit,onClose:()->Unit){
    val draft=remember(doc){mutableStateListOf<GraphCurve>().apply{addAll(doc.curves.ifEmpty{listOf(GraphCurve(""))})}}
    val max=if(doc.kind==GraphKind.SURFACE)3 else 8
    val keyboard=LocalSoftwareKeyboardController.current
    val invalid=remember{mutableStateMapOf<Int,String>()}
    AlertDialog(onDismissRequest=onClose,title={Text(if(doc.kind==GraphKind.POINTS)"Edit points" else "Edit functions")},
        text={
            Column(Modifier.fillMaxWidth().heightIn(max=430.dp).verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(12.dp)){
                Text(example(doc.kind),style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
                draft.forEachIndexed{i,c->
                    Column(verticalArrangement=Arrangement.spacedBy(3.dp)){
                        Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){
                            Box(Modifier.size(12.dp).clip(CircleShape).background(colors[i%colors.size]))
                            Spacer(Modifier.width(8.dp))
                            Text(if(doc.kind==GraphKind.POINTS)"Series ${i+1}" else "Function ${i+1}",Modifier.weight(1f),style=MaterialTheme.typography.labelLarge)
                            IconButton(onClick={draft[i]=c.copy(visible=!c.visible)},modifier=Modifier.size(40.dp)){Icon(if(c.visible)Icons.Rounded.Visibility else Icons.Rounded.VisibilityOff,if(c.visible)"Hide function ${i+1}" else "Show function ${i+1}")}
                            IconButton(onClick={if(draft.size==1)draft[0]=GraphCurve("") else draft.removeAt(i);invalid.clear()},modifier=Modifier.size(40.dp)){Icon(Icons.Rounded.Close,"Remove function ${i+1}")}
                        }
                        OutlinedTextField(c.expression,{draft[i]=c.copy(expression=it.take(10000));invalid.remove(i)},modifier=Modifier.fillMaxWidth().testTag("curve-field-$i"),
                            placeholder={Text(example(doc.kind),maxLines=1,overflow=TextOverflow.Ellipsis)},singleLine=doc.kind!=GraphKind.POINTS,
                            minLines=if(doc.kind==GraphKind.POINTS)2 else 1,maxLines=if(doc.kind==GraphKind.POINTS)5 else 1,
                            isError=invalid.containsKey(i),supportingText=if(invalid.containsKey(i)){{Text(invalid[i]!!)}}else null,
                            keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Ascii))
                    }
                }
                if(draft.size<max)OutlinedButton(onClick={draft.add(GraphCurve(""))},modifier=Modifier.fillMaxWidth()){Icon(Icons.Rounded.Add,null);Spacer(Modifier.width(6.dp));Text(if(doc.kind==GraphKind.POINTS)"Add series" else "Add function")}
                if(errors.isNotEmpty())Text("The plot reports: ${errors.first().second}",style=MaterialTheme.typography.labelSmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
            }
        },
        confirmButton={Button(onClick={
            invalid.clear()
            draft.forEachIndexed{i,c->if(c.visible)graphError(c.expression,doc)?.let{invalid[i]=it}}
            if(invalid.isEmpty()){keyboard?.hide();onApply(doc.copy(curves=draft.filter{it.expression.isNotBlank()}.toList()))}
        }){Text("Plot")}},
        dismissButton={TextButton(onClick=onClose){Text("Cancel")}})
}

@Composable
private fun NumericField(label:String,value:String,onChange:(String)->Unit,modifier:Modifier=Modifier){
    OutlinedTextField(value,onChange,modifier=modifier,label={Text(label,maxLines=1)},singleLine=true,keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Ascii))
}
@Composable
private fun ToggleRow(label:String,value:Boolean,onChange:(Boolean)->Unit){
    Row(Modifier.fillMaxWidth().heightIn(min=42.dp),verticalAlignment=Alignment.CenterVertically){
        Text(label,Modifier.weight(1f),style=MaterialTheme.typography.bodyMedium);Switch(value,onChange)
    }
}
@Composable
internal fun GraphSettingsDialog(doc:GraphDocument,view:Viewport,onApply:(GraphDocument,Viewport)->Unit,onClose:()->Unit){
    var x by rememberSaveable{mutableStateOf(formatNumber(view.x))}
    var y by rememberSaveable{mutableStateOf(formatNumber(view.y))}
    var range by rememberSaveable{mutableStateOf(formatNumber(view.halfWidth*2))}
    var tMin by rememberSaveable{mutableStateOf(formatNumber(doc.tMin))}
    var tMax by rememberSaveable{mutableStateOf(formatNumber(doc.tMax))}
    var domain by rememberSaveable{mutableStateOf(formatNumber(doc.domain))}
    var a by rememberSaveable{mutableStateOf(formatNumber(doc.a))}
    var b by rememberSaveable{mutableStateOf(formatNumber(doc.b))}
    var c by rememberSaveable{mutableStateOf(formatNumber(doc.c))}
    var grid by rememberSaveable{mutableStateOf(doc.grid)}
    var axes by rememberSaveable{mutableStateOf(doc.axes)}
    var connect by rememberSaveable{mutableStateOf(doc.connectPoints)}
    var wire by rememberSaveable{mutableStateOf(doc.wireframe)}
    var quality by rememberSaveable{mutableIntStateOf(doc.quality)}
    var error by remember{mutableStateOf<String?>(null)}
    val keyboard=LocalSoftwareKeyboardController.current
    AlertDialog(onDismissRequest=onClose,title={Text("Graph settings")},
        text={Column(Modifier.fillMaxWidth().heightIn(max=430.dp).verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(8.dp)){
            if(doc.kind==GraphKind.SURFACE)NumericField("Domain ±",domain,{domain=it},Modifier.fillMaxWidth())
            else{
                Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){NumericField("Center x",x,{x=it},Modifier.weight(1f));NumericField("Center y",y,{y=it},Modifier.weight(1f))}
                NumericField("Visible x width",range,{range=it},Modifier.fillMaxWidth())
            }
            if(doc.kind==GraphKind.POLAR||doc.kind==GraphKind.PARAMETRIC){
                Text("Parameter interval (${doc.angle.name.lowercase()})",style=MaterialTheme.typography.labelLarge)
                Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){NumericField("t min",tMin,{tMin=it},Modifier.weight(1f));NumericField("t max",tMax,{tMax=it},Modifier.weight(1f))}
            }
            if(doc.kind!=GraphKind.POINTS){
                Text("Parameters",style=MaterialTheme.typography.labelLarge)
                Row(horizontalArrangement=Arrangement.spacedBy(6.dp)){
                    NumericField("a",a,{a=it},Modifier.weight(1f));NumericField("b",b,{b=it},Modifier.weight(1f));NumericField("c",c,{c=it},Modifier.weight(1f))
                }
                Text("Use a, b or c in any expression.",style=MaterialTheme.typography.labelSmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
            }
            ToggleRow("Grid",grid){grid=it};ToggleRow("Axes and labels",axes){axes=it}
            if(doc.kind==GraphKind.SURFACE)ToggleRow("Wireframe",wire){wire=it}
            if(doc.kind==GraphKind.POINTS)ToggleRow("Connect points",connect){connect=it}
            Text("Plot detail",style=MaterialTheme.typography.labelLarge)
            Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(5.dp)){
                listOf("Fast","Balanced","Fine").forEachIndexed{i,s->SmallControl(s,{quality=i},quality==i,Modifier.weight(1f))}
            }
            error?.let{Text(it,color=MaterialTheme.colorScheme.error,style=MaterialTheme.typography.labelMedium)}
        }},
        confirmButton={Button(onClick={
            fun num(s:String)=runCatching{compileGraphExpression(s,Angle.RAD,emptySet()).at(0.0,0.0,0.0)}.getOrNull()?.takeIf{it.isFinite()}?:throw IllegalArgumentException("Enter finite numeric values")
            try{
                val xx=num(x);val yy=num(y);val r=num(range);val lo=num(tMin);val hi=num(tMax);val dom=num(domain)
                require(r in 2e-6..2e9&&abs(xx)<=1e12&&abs(yy)<=1e12){"Viewport is outside the supported range"}
                require(lo<hi&&hi-lo<=1e9){"Parameter interval must be increasing"}
                require(dom in 1e-6..1e8){"Domain must be positive"}
                val d=doc.copy(tMin=lo,tMax=hi,domain=dom,a=num(a),b=num(b),c=num(c),grid=grid,axes=axes,wireframe=wire,connectPoints=connect,quality=quality)
                keyboard?.hide();onApply(d,Viewport(xx,yy,r/2))
            }catch(e:Exception){error=e.message}
        }){Text("Apply")}},
        dismissButton={TextButton(onClick=onClose){Text("Cancel")}})
}

@Composable
internal fun GraphWorkspaceDialog(kind:GraphKind,store:GraphStore,onSave:(String)->Unit,onLoad:(GraphWorkspace)->Unit,onClose:()->Unit){
    var gallery by rememberSaveable{mutableStateOf(false)}
    var name by rememberSaveable{mutableStateOf("")}
    var saved by remember{mutableStateOf(store.named())}
    val keyboard=LocalSoftwareKeyboardController.current
    AlertDialog(onDismissRequest=onClose,title={Text("Graph workspaces")},text={
        Column(Modifier.fillMaxWidth().heightIn(max=440.dp),verticalArrangement=Arrangement.spacedBy(8.dp)){
            Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(6.dp)){
                SmallControl("Saved",{gallery=false},!gallery,Modifier.weight(1f));SmallControl("Gallery",{gallery=true},gallery,Modifier.weight(1f))
            }
            if(!gallery){
                OutlinedTextField(name,{name=it.take(64)},modifier=Modifier.fillMaxWidth().testTag("workspace-name"),label={Text("Workspace name")},singleLine=true)
                Button(onClick={keyboard?.hide();onSave(name.trim());saved=store.named();name=""},enabled=name.isNotBlank(),modifier=Modifier.fillMaxWidth()){Icon(Icons.Rounded.Save,null,Modifier.size(20.dp));Spacer(Modifier.width(8.dp));Text("Save current graph")}
            }
            Column(Modifier.weight(1f,false).verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(5.dp)){
                if(gallery)graphPresets.sortedBy{if(it.kind==kind)0 else 1}.forEach{p->
                    Surface(onClick={
                        val d=GraphDocument.defaults(p.kind).copy(curves=p.expressions.map{GraphCurve(it)})
                        onLoad(GraphWorkspace(p.name,d,Viewport(halfWidth=if(p.kind==GraphKind.CARTESIAN)6.0 else 5.0)))
                    },color=MaterialTheme.colorScheme.surfaceContainerLow,shape=RoundedCornerShape(14.dp),modifier=Modifier.fillMaxWidth()){
                        Column(Modifier.padding(12.dp)){Text(p.name,style=MaterialTheme.typography.bodyLarge);Text(p.kind.label,style=MaterialTheme.typography.labelSmall,color=MaterialTheme.colorScheme.onSurfaceVariant)}
                    }
                }else if(saved.isEmpty())Text("No saved graphs yet.",Modifier.padding(vertical=10.dp),style=MaterialTheme.typography.bodyMedium,color=MaterialTheme.colorScheme.onSurfaceVariant)
                else saved.forEach{w->
                    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(MaterialTheme.colorScheme.surfaceContainerLow),verticalAlignment=Alignment.CenterVertically){
                        Column(Modifier.weight(1f).clickable{keyboard?.hide();onLoad(w)}.padding(12.dp)){
                            Text(w.name,style=MaterialTheme.typography.bodyLarge,maxLines=1,overflow=TextOverflow.Ellipsis)
                            Text("${w.doc.kind.label} · ${w.doc.curves.size} series",style=MaterialTheme.typography.labelSmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        IconButton(onClick={store.delete(w.id);saved=store.named()}){Icon(Icons.Rounded.DeleteOutline,"Delete ${w.name}")}
                    }
                }
            }
        }
    },confirmButton={TextButton(onClick=onClose){Text("Done")}})
}

private enum class AnalysisOp(val title:String){ROOTS("Roots"),INTERSECTIONS("Intersections"),SLOPE("Slope"),EXTREMA("Extrema"),AREA("Integral"),TABLE("Table")}

@Composable
internal fun GraphAnalysisDialog(doc:GraphDocument,selected:Int,view:Viewport,onClose:()->Unit){
    val context=LocalContext.current
    val keyboard=LocalSoftwareKeyboardController.current
    val scope=rememberCoroutineScope()
    val available=doc.curves.indices.filter{doc.curves[it].visible&&doc.curves[it].expression.isNotBlank()}
    var index by rememberSaveable{mutableIntStateOf(selected.takeIf{it in available}?:available.firstOrNull()?:0)}
    var other by rememberSaveable{mutableIntStateOf(available.firstOrNull{it!=index}?:index)}
    val operations=if(doc.kind==GraphKind.CARTESIAN)AnalysisOp.entries else listOf(AnalysisOp.TABLE)
    var operation by rememberSaveable{mutableStateOf(operations.first().name)}
    val op=AnalysisOp.valueOf(operation)
    val parameter=doc.kind==GraphKind.POLAR||doc.kind==GraphKind.PARAMETRIC
    var lo by rememberSaveable{mutableStateOf(formatNumber(if(parameter)doc.tMin else view.x-view.halfWidth))}
    var hi by rememberSaveable{mutableStateOf(formatNumber(if(parameter)doc.tMax else view.x+view.halfWidth))}
    var at by rememberSaveable{mutableStateOf("0")}
    var step by rememberSaveable{mutableStateOf(formatNumber(if(parameter)(doc.tMax-doc.tMin)/20 else 1.0))}
    var result by remember{mutableStateOf("")}
    var busy by remember{mutableStateOf(false)}
    var failed by remember{mutableStateOf(false)}
    val fmt:(Double)->String={if(it.isFinite())formatNumber(it)else "undefined"}
    fun calculate(){
        keyboard?.hide();busy=true;failed=false;result=""
        scope.launch{
            try{
                val value=withContext(Dispatchers.Default){
                    fun n(s:String)=compileGraphExpression(s,Angle.RAD,emptySet()).at(0.0,0.0,0.0).also{require(it.isFinite()){"Enter a finite number"}}
                    val expr=doc.curves.getOrNull(index)?.expression?:error("Select a function")
                    val f=if(doc.kind==GraphKind.CARTESIAN)cartesianFunction(expr,doc) else null
                    val fn:(Double)->Double={xx->f!!.at(xx,0.0,0.0)}
                    fun interval():Pair<Double,Double>{val l=n(lo);val h=n(hi);require(l<h&&h-l<=1e9){"Enter an increasing interval"};return l to h}
                    when(op){
                        AnalysisOp.ROOTS->{val(l,h)=interval();val roots=graphRoots(fn,l,h);if(roots.isEmpty())"No roots detected in interval" else roots.joinToString("\n"){"x = ${fmt(it)}"}}
                        AnalysisOp.INTERSECTIONS->{
                            require(other!=index){"Select two different functions"}
                            val g=cartesianFunction(doc.curves[other].expression,doc);val(l,h)=interval()
                            val roots=graphRoots({xx->fn(xx)-g.at(xx,0.0,0.0)},l,h)
                            if(roots.isEmpty())"No intersections detected" else roots.joinToString("\n"){"(${fmt(it)}, ${fmt(fn(it))})"}
                        }
                        AnalysisOp.SLOPE->{val xx=n(at);"f(${fmt(xx)}) = ${fmt(fn(xx))}\nf′(${fmt(xx)}) ≈ ${fmt(graphSlope(fn,xx))}"}
                        AnalysisOp.EXTREMA->{
                            val(l,h)=interval();val roots=graphRoots({xx->graphSlope(fn,xx)},l,h)
                            val extrema=roots.mapNotNull{xx->
                                val delta=max(1e-5,(h-l)/10000);val left=graphSlope(fn,xx-delta);val right=graphSlope(fn,xx+delta)
                                if(left*right<0)"${if(left>0)"Maximum" else "Minimum"}: (${fmt(xx)}, ${fmt(fn(xx))})" else null
                            }
                            if(extrema.isEmpty())"No extrema detected" else extrema.joinToString("\n")
                        }
                        AnalysisOp.AREA->{val(l,h)=interval();"Signed integral ≈ ${fmt(graphIntegral(fn,l,h))}"}
                        AnalysisOp.TABLE->{
                            if(doc.kind==GraphKind.POINTS){
                                val p=parseGraphPoints(expr)
                                "x, y\n"+(p.indices step 2).joinToString("\n"){"${fmt(p[it])}, ${fmt(p[it+1])}"}
                            }else if(doc.kind==GraphKind.IMPLICIT){
                                val implicit=compileImplicit(expr,doc);val xx=n(at);val(l,h)=interval()
                                val roots=graphRoots({yy->implicit.fn.at(xx,yy,0.0)},l,h)
                                "x = ${fmt(xx)}\n"+if(roots.isEmpty())"No boundary points detected" else roots.joinToString("\n"){"y = ${fmt(it)}"}
                            }else{
                                val(l,h)=interval();val s=n(step);require(s>0&&(h-l)/s<=499){"Use a positive step and at most 500 rows"}
                                val pair=if(doc.kind==GraphKind.PARAMETRIC)parameterFunctions(expr,doc)else null
                                val polar=if(doc.kind==GraphKind.POLAR)polarFunction(expr,doc)else null
                                val count=floor((h-l)/s+1e-8).toInt()+1
                                val header=if(pair!=null)"t, x, y" else if(polar!=null)"t, r, x, y" else "x, y"
                                header+"\n"+(0 until count).joinToString("\n"){i->
                                    val xx=l+s*i
                                    when{pair!=null->"${fmt(xx)}, ${fmt(pair.first.at(0.0,0.0,xx))}, ${fmt(pair.second.at(0.0,0.0,xx))}"
                                        polar!=null->{val r=polar.at(0.0,0.0,xx);val t=if(doc.angle==Angle.DEG)xx*PI/180 else xx;"${fmt(xx)}, ${fmt(r)}, ${fmt(r*cos(t))}, ${fmt(r*sin(t))}"}
                                        else->"${fmt(xx)}, ${fmt(fn(xx))}"}
                                }
                            }
                        }
                    }
                }
                result=value
            }catch(e:Exception){if(e is kotlinx.coroutines.CancellationException)throw e;failed=true;result=e.message?:"Unable to analyze graph"}
            finally{busy=false}
        }
    }
    @Composable fun CurvePicker(label:String,i:Int,onChoose:(Int)->Unit){
        var expanded by remember{mutableStateOf(false)}
        Box(Modifier.fillMaxWidth()){
            OutlinedButton(onClick={expanded=true},modifier=Modifier.fillMaxWidth()){
                Text("$label: ${doc.curves.getOrNull(i)?.expression.orEmpty()}",Modifier.weight(1f),maxLines=1,overflow=TextOverflow.Ellipsis);Icon(Icons.Rounded.ArrowDropDown,null)
            }
            DropdownMenu(expanded,{expanded=false}){available.forEach{j->DropdownMenuItem(text={Text(doc.curves[j].expression,maxLines=1,overflow=TextOverflow.Ellipsis)},onClick={expanded=false;onChoose(j)})}}
        }
    }
    AlertDialog(onDismissRequest=onClose,title={Text("Graph analysis")},text={
        Column(Modifier.fillMaxWidth().heightIn(max=450.dp).verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(9.dp)){
            CurvePicker("Function",index){index=it;result="";if(other==it)other=available.firstOrNull{j->j!=it}?:it}
            if(operations.size>1){
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(5.dp)){operations.forEach{o->SmallControl(o.title,{operation=o.name;result=""},o==op)}}
            }
            if(op==AnalysisOp.INTERSECTIONS)CurvePicker("Second",other){other=it;result=""}
            if(op==AnalysisOp.SLOPE)NumericField("x",at,{at=it},Modifier.fillMaxWidth())
            else if(doc.kind!=GraphKind.POINTS){
                if(doc.kind==GraphKind.IMPLICIT)NumericField("x",at,{at=it},Modifier.fillMaxWidth())
                Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){NumericField(if(parameter)"t min" else if(doc.kind==GraphKind.IMPLICIT)"y min" else "x min",lo,{lo=it},Modifier.weight(1f));NumericField(if(parameter)"t max" else if(doc.kind==GraphKind.IMPLICIT)"y max" else "x max",hi,{hi=it},Modifier.weight(1f))}
                if(op==AnalysisOp.TABLE&&doc.kind!=GraphKind.IMPLICIT)NumericField("Step",step,{step=it},Modifier.fillMaxWidth())
            }
            if(doc.kind==GraphKind.IMPLICIT)Text("Find boundary y-values at the chosen x.",style=MaterialTheme.typography.labelSmall)
            if(busy)LinearProgressIndicator(Modifier.fillMaxWidth())
            if(result.isNotEmpty()){
                Surface(color=MaterialTheme.colorScheme.surfaceContainerLow,shape=RoundedCornerShape(12.dp),modifier=Modifier.fillMaxWidth()){
                    Text(result,Modifier.padding(12.dp).testTag("analysis-result"),style=MaterialTheme.typography.bodyMedium,color=if(failed)MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface)
                }
                if(!failed)TextButton(onClick={copy(context,result)}){Icon(Icons.Rounded.ContentCopy,null,Modifier.size(18.dp));Spacer(Modifier.width(5.dp));Text("Copy result")}
            }
            if(doc.kind==GraphKind.CARTESIAN&&op!=AnalysisOp.TABLE)Text("Numerical estimates within the selected interval; roots or extrema may be missed for rapidly varying or discontinuous functions.",style=MaterialTheme.typography.labelSmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
        }
    },confirmButton={Button(onClick={calculate()},enabled=!busy&&available.isNotEmpty()){Text("Calculate")}},dismissButton={TextButton(onClick=onClose){Text("Close")}})
}
