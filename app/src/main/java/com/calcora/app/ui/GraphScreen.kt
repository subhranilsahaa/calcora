package com.calcora.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import com.calcora.app.engine.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.*

private data class Plot(val points:List<Pair<Double,Double>>)
@Composable
fun GraphScreen(angle:Angle){
    var threeD by rememberSaveable{mutableStateOf(false)}
    Column(Modifier.fillMaxSize()){
        Row(Modifier.padding(horizontal=16.dp),horizontalArrangement=Arrangement.spacedBy(8.dp)){
            FilterChip(selected=!threeD,onClick={threeD=false},label={Text("2D")})
            FilterChip(selected=threeD,onClick={threeD=true},label={Text("3D")})
        }
        Box(Modifier.weight(1f)){if(threeD)Graph3D(angle) else Graph2D(angle)}
    }
}
@Composable
private fun Graph2D(angle:Angle){
    var expressions by rememberSaveable{mutableStateOf("sin(x)\nx^2/4")}
    var range by rememberSaveable{mutableStateOf(10.0)}
    var centerX by rememberSaveable{mutableStateOf(0.0)}
    var centerY by rememberSaveable{mutableStateOf(0.0)}
    var plots by remember{mutableStateOf(emptyList<Plot>())}
    var error by remember{mutableStateOf<String?>(null)}
    val lo=centerX-range;val hi=centerX+range
    LaunchedEffect(expressions,angle,lo,hi){
        kotlinx.coroutines.delay(130)
        try{
            val result=withContext(Dispatchers.Default){
                expressions.lines().filter{it.isNotBlank()}.take(4).map{line->
                    val fn=Parser(line.removePrefix("y=")).parse().function(angle)
                    Plot(List(801){i->val x=lo+(hi-lo)*i/800
                        x to runCatching{fn(x)}.getOrDefault(Double.NaN)})
                }
            }
            plots=result;error=null
        }catch(e:Exception){if(e is kotlinx.coroutines.CancellationException)throw e;error=e.message;plots=emptyList()}
    }
    val primary=MaterialTheme.colorScheme.primary
    val colors=listOf(primary,MaterialTheme.colorScheme.tertiary,MaterialTheme.colorScheme.secondary,MaterialTheme.colorScheme.error)
    val grid=MaterialTheme.colorScheme.outlineVariant
    val axis=MaterialTheme.colorScheme.outline
    Column(Modifier.fillMaxSize().padding(16.dp),verticalArrangement=Arrangement.spacedBy(12.dp)){
        OutlinedTextField(expressions,{expressions=it.take(1000)},label={Text("Functions (one per line)")},supportingText={Text("Use x. Up to four functions.")},modifier=Modifier.fillMaxWidth(),maxLines=4)
        Row(horizontalArrangement=Arrangement.spacedBy(8.dp),verticalAlignment=Alignment.CenterVertically){
            AssistChip(onClick={range=(range/1.5).coerceAtLeast(.001)},label={Text("Zoom +")})
            AssistChip(onClick={range=(range*1.5).coerceAtMost(10000.0)},label={Text("Zoom −")})
            AssistChip(onClick={range=10.0;centerX=0.0;centerY=0.0},label={Text("Reset")})
        }
        error?.let{Text(it,color=MaterialTheme.colorScheme.error)}
        Surface(Modifier.weight(1f).fillMaxWidth(),shape=RoundedCornerShape(24.dp),color=MaterialTheme.colorScheme.surfaceVariant){
            Canvas(Modifier.fillMaxSize().pointerInput(Unit){
                detectTransformGestures{_,pan,zoom,_->
                    val r=range
                    centerX-=pan.x.toDouble()/size.width*(2*r)
                    centerY+=pan.y.toDouble()/size.height*(2*r)
                    range=(r/zoom.toDouble()).coerceIn(.001,10000.0)
                }
            }){
                val w=size.width;val h=size.height
                fun px(x:Double)=((x-centerX+range)/(2*range)*w).toFloat()
                fun py(y:Double)=((centerY+range-y)/(2*range)*h).toFloat()
                val step=10.0.pow(floor(log10(range/3.0)))
                val tick=if(range/step>8)step*5 else step
                val startX=floor((centerX-range)/tick)*tick
                val startY=floor((centerY-range)/tick)*tick
                for(i in 0..30){
                    val x=startX+i*tick;val y=startY+i*tick
                    if(x<=centerX+range)drawLine(grid,Offset(px(x),0f),Offset(px(x),h))
                    if(y<=centerY+range)drawLine(grid,Offset(0f,py(y)),Offset(w,py(y)))
                }
                if(px(0.0) in 0f..w)drawLine(axis,Offset(px(0.0),0f),Offset(px(0.0),h),2.dp.toPx())
                if(py(0.0) in 0f..h)drawLine(axis,Offset(0f,py(0.0)),Offset(w,py(0.0)),2.dp.toPx())
                plots.forEachIndexed{index,plot->
                    var previous:Offset?=null
                    plot.points.forEach{(x,y)->
                        val point=Offset(px(x),py(y))
                        if(!y.isFinite()||abs(point.y)>h*20){previous=null}
                        else{
                            val last=previous
                            if(last!=null&&abs(last.y-point.y)<h*.8f)drawLine(colors[index%colors.size],last,point,2.5.dp.toPx())
                            previous=point
                        }
                    }
                }
            }
        }
        Text("x: ${formatNumber(lo)} … ${formatNumber(hi)}    y: ${formatNumber(centerY-range)} … ${formatNumber(centerY+range)}",style=MaterialTheme.typography.labelMedium)
        expressions.lines().filter{it.isNotBlank()}.take(4).forEachIndexed{i,line->Text("●  $line",color=colors[i],style=MaterialTheme.typography.labelLarge)}
    }
}

private data class Point3(val x:Double,val y:Double,val z:Double)

@Composable
private fun Graph3D(angle:Angle){
    var expression by rememberSaveable{mutableStateOf("sin(sqrt(x^2+y^2))")}
    var yaw by rememberSaveable{mutableStateOf(-.7)}
    var tilt by rememberSaveable{mutableStateOf(.65)}
    var domain by rememberSaveable{mutableStateOf(5.0)}
    var mesh by remember{mutableStateOf(emptyList<List<Point3>>())}
    var error by remember{mutableStateOf<String?>(null)}
    LaunchedEffect(expression,domain,angle){
        kotlinx.coroutines.delay(150)
        try{
            mesh=withContext(Dispatchers.Default){
                val e=Parser(expression.removePrefix("z=")).parse()
                List(35){i->List(35){j->
                    val x=-domain+2*domain*i/34;val y=-domain+2*domain*j/34
                    val z=runCatching{e.eval(mapOf("x" to Complex(x),"y" to Complex(y)),angle).real()}.getOrDefault(Double.NaN)
                    Point3(x,y,z)
                }}
            };error=null
        }catch(e:Exception){if(e is kotlinx.coroutines.CancellationException)throw e;error=e.message;mesh=emptyList()}
    }
    val primary=MaterialTheme.colorScheme.primary
    val secondary=MaterialTheme.colorScheme.tertiary
    val axis=MaterialTheme.colorScheme.outline
    Column(Modifier.fillMaxSize().padding(16.dp),verticalArrangement=Arrangement.spacedBy(12.dp)){
        OutlinedTextField(expression,{expression=it.take(1000)},modifier=Modifier.fillMaxWidth(),label={Text("z = f(x, y)")})
        Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){
            AssistChip(onClick={domain=(domain/1.5).coerceAtLeast(.1)},label={Text("Domain +")})
            AssistChip(onClick={domain=(domain*1.5).coerceAtMost(100.0)},label={Text("Domain −")})
            AssistChip(onClick={yaw=-.7;tilt=.65;domain=5.0},label={Text("Reset")})
        }
        error?.let{Text(it,color=MaterialTheme.colorScheme.error)}
        Surface(Modifier.weight(1f).fillMaxWidth(),color=MaterialTheme.colorScheme.surfaceVariant,shape=RoundedCornerShape(24.dp)){
            Canvas(Modifier.fillMaxSize().pointerInput(Unit){
                detectDragGestures{change,drag->
                    change.consume()
                    yaw+=drag.x.toDouble()*.009
                    tilt=(tilt+drag.y.toDouble()*.009).coerceIn(-1.4,1.4)
                }
            }){
                val scale=min(size.width,size.height)*.32/domain
                fun project(p:Point3):Offset{
                    val xx=p.x*cos(yaw)-p.y*sin(yaw)
                    val yy=p.x*sin(yaw)+p.y*cos(yaw)
                    val zz=p.z.coerceIn(-domain*3,domain*3)
                    return Offset(size.width/2+(xx*scale).toFloat(),size.height/2+((yy*sin(tilt)-zz*cos(tilt))*scale).toFloat())
                }
                val origin=project(Point3(0.0,0.0,0.0))
                listOf(Point3(domain,0.0,0.0),Point3(0.0,domain,0.0),Point3(0.0,0.0,domain)).forEach{drawLine(axis,origin,project(it),2.dp.toPx())}
                for(i in mesh.indices)for(j in mesh[i].indices){
                    val a=mesh[i][j]
                    if(!a.z.isFinite()||abs(a.z)>domain*3)continue
                    if(i+1<mesh.size){val b=mesh[i+1][j];if(b.z.isFinite()&&abs(b.z)<=domain*3)drawLine(primary,project(a),project(b),1.3.dp.toPx())}
                    if(j+1<mesh[i].size){val b=mesh[i][j+1];if(b.z.isFinite()&&abs(b.z)<=domain*3)drawLine(secondary,project(a),project(b),1.3.dp.toPx())}
                }
            }
        }
        Text("Drag to rotate • x, y in [−${formatNumber(domain)}, ${formatNumber(domain)}]",style=MaterialTheme.typography.labelMedium)
    }
}
