package com.calcora.app.ui

import android.graphics.Paint
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.calcora.app.engine.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlin.math.*

private data class Plot(val expression:String,val points:List<Pair<Double,Double>>,val error:String?=null)
private enum class GraphMode(val title:String){CARTESIAN("2D"),PARAMETRIC("Param."),POLAR("Polar"),SURFACE("3D")}
@Composable
fun GraphScreen(angle:Angle){
    var selection by rememberSaveable{mutableStateOf(GraphMode.CARTESIAN.name)}
    // Graph angle is independent: conventional radian graphing by default.
    var graphAngle by rememberSaveable{mutableStateOf(Angle.RAD.name)}
    val current=GraphMode.valueOf(selection)
    val holder=rememberSaveableStateHolder()
    Column(Modifier.fillMaxSize().padding(start=10.dp,end=10.dp,bottom=8.dp),verticalArrangement=Arrangement.spacedBy(8.dp)){
        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(4.dp),verticalAlignment=Alignment.CenterVertically){
            GraphMode.entries.forEach{mode->SmallControl(mode.title,{selection=mode.name},selection==mode.name,Modifier.weight(1f))}
            SmallControl(graphAngle,{graphAngle=if(graphAngle=="RAD")"DEG" else "RAD"})
        }
        Box(Modifier.weight(1f)){
            holder.SaveableStateProvider(selection){
                if(current==GraphMode.SURFACE)Graph3D(Angle.valueOf(graphAngle))
                else Graph2D(Angle.valueOf(graphAngle),current)
            }
        }
    }
}

private fun defaultExpression(mode:GraphMode)=when(mode){
    GraphMode.PARAMETRIC->"cos(t), sin(t)"
    GraphMode.POLAR->"2*cos(3*t)"
    else->"sin(x)\nx^2/4"
}
private fun niceTick(target:Double):Double{
    val power=10.0.pow(floor(log10(target.coerceAtLeast(1e-12))))
    return listOf(1.0,2.0,5.0,10.0).first{it*power>=target}*power
}
@Composable
private fun Graph2D(angle:Angle,mode:GraphMode){
    var expressions by rememberSaveable{mutableStateOf(defaultExpression(mode))}
    var range by rememberSaveable{mutableStateOf(if(mode==GraphMode.CARTESIAN)6.0 else 3.0)}
    var centerX by rememberSaveable{mutableStateOf(0.0)}
    var centerY by rememberSaveable{mutableStateOf(0.0)}
    var plots by remember{mutableStateOf(emptyList<Plot>())}
    var loading by remember{mutableStateOf(true)}
    var editor by rememberSaveable{mutableStateOf(false)}
    var trace by remember{mutableStateOf<Pair<Double,Double>?>(null)}
    var tracing by rememberSaveable{mutableStateOf(false)}
    val lines=expressions.lines().map{it.trim()}.filter{it.isNotEmpty()}.take(4)
    val colors=MaterialTheme.colorScheme
    val series=listOf(colors.primary,colors.tertiary,Color(0xFF6BBCA4),Color(0xFFE9A45F))
    val muted=colors.onSurfaceVariant
    val grid=colors.outlineVariant.copy(alpha=.58f)
    val axis=colors.outline
    LaunchedEffect(expressions,angle,range,centerX,mode){
        loading=true
        delay(80)
        val lo=centerX-range;val hi=centerX+range
        plots=withContext(Dispatchers.Default){
            lines.map{line->
                try{
                    val points=when(mode){
                        GraphMode.CARTESIAN->{
                            val fn=Parser(line.removePrefix("y=")).parse().function(angle)
                            List(1001){i->val x=lo+(hi-lo)*i/1000
                                x to runCatching{fn(x)}.getOrDefault(Double.NaN)}
                        }
                        GraphMode.PARAMETRIC->{
                            val components=splitPlotPair(line)
                            val xFn=Parser(components.first).parse();val yFn=Parser(components.second).parse()
                            List(1001){i->val t=2*PI*i/1000
                                val v=mapOf("t" to Complex(if(angle==Angle.DEG)t*180/PI else t))
                                runCatching{xFn.eval(v,angle).real() to yFn.eval(v,angle).real()}.getOrDefault(Double.NaN to Double.NaN)}
                        }
                        GraphMode.POLAR->{
                            val fn=Parser(line.removePrefix("r=")).parse()
                            List(1001){i->val t=2*PI*i/1000
                                val r=runCatching{fn.eval(mapOf("t" to Complex(if(angle==Angle.DEG)t*180/PI else t)),angle).real()}.getOrDefault(Double.NaN)
                                r*cos(t) to r*sin(t)}
                        }
                        else->emptyList()
                    }
                    Plot(line,points,if(points.none{it.first.isFinite()&&it.second.isFinite()})"No real points in this range" else null)
                }catch(e:CancellationException){throw e}catch(e:Exception){Plot(line,emptyList(),e.message?:"Invalid function")}
            }
        }
        loading=false
    }
    if(editor)GraphEditor(expressions,mode,{expressions=it;editor=false;trace=null},{editor=false})
    Column(Modifier.fillMaxSize(),verticalArrangement=Arrangement.spacedBy(6.dp)){
        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(15.dp)).background(colors.surfaceContainerLow).clickable{editor=true}.padding(horizontal=12.dp,vertical=9.dp),verticalAlignment=Alignment.CenterVertically){
            Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(4.dp)){
                if(lines.isEmpty())Text("Add a function",style=MaterialTheme.typography.bodyMedium)
                lines.forEachIndexed{i,line->
                    Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(8.dp)){
                        Box(Modifier.size(9.dp).clip(CircleShape).background(series[i]))
                        Text(line,style=MaterialTheme.typography.bodyMedium,fontWeight=FontWeight.Medium,maxLines=1,overflow=TextOverflow.Ellipsis)
                    }
                }
            }
            Icon(Icons.Rounded.Edit,"Edit functions",Modifier.size(20.dp),tint=colors.primary)
        }
        val error=plots.firstOrNull{it.error!=null}
        if(error!=null)Text(error.expression+": "+error.error,style=MaterialTheme.typography.labelSmall,color=colors.error,maxLines=2)
        Box(Modifier.weight(1f).fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(colors.surfaceContainerLowest)){
            Canvas(Modifier.fillMaxSize().testTag("graph-canvas").semantics{contentDescription=if(plots.any{it.points.any{p->p.first.isFinite()&&p.second.isFinite()}})"Plotted functions" else "Graph axes"}.pointerInput(tracing){
                detectTransformGestures{centroid,pan,zoom,_->
                    val old=range
                    val new=(old/zoom.toDouble()).coerceIn(.0001,1e7)
                    val scale=size.width/(2*old)
                    val newScale=size.width/(2*new)
                    val dx=centroid.x-size.width/2f;val dy=centroid.y-size.height/2f
                    centerX+=dx/scale-(dx+pan.x)/newScale
                    centerY-=dy/scale-(dy+pan.y)/newScale
                    range=new;trace=null
                }
            }.pointerInput(tracing,plots,range,centerX,centerY){
                detectTapGestures{p->
                    if(tracing){
                        val scale=size.width/(2*range)
                        val tx=centerX+(p.x-size.width/2)/scale
                        val ty=centerY-(p.y-size.height/2)/scale
                        trace=plots.asSequence().flatMap{it.points.asSequence()}.filter{it.first.isFinite()&&it.second.isFinite()}
                            .minByOrNull{(x,y)->(x-tx)*(x-tx)+(y-ty)*(y-ty)}
                    }
                }
            }){
                val w=size.width;val h=size.height
                val scale=w/(2*range)
                val vertical=h/(2*scale)
                fun px(x:Double)=(w/2+(x-centerX)*scale).toFloat()
                fun py(y:Double)=(h/2-(y-centerY)*scale).toFloat()
                val tick=niceTick(46.dp.toPx()/scale)
                val xStart=floor((centerX-range)/tick)*tick
                val yStart=floor((centerY-vertical)/tick)*tick
                val paint=Paint(Paint.ANTI_ALIAS_FLAG).apply{color=muted.toArgb();textSize=10.dp.toPx()}
                val axisX=px(0.0).coerceIn(2.dp.toPx(),w-32.dp.toPx())
                val axisY=py(0.0).coerceIn(15.dp.toPx(),h-15.dp.toPx())
                clipRect{
                    for(i in 0..100){
                        val x=xStart+i*tick
                        val y=yStart+i*tick
                        if(x<=centerX+range+tick){
                            val p=px(x)
                            drawLine(grid,Offset(p,0f),Offset(p,h),.7.dp.toPx())
                            if(abs(x)>tick*.1)drawIntoCanvas{c->c.nativeCanvas.drawText(formatNumber(x),p+3.dp.toPx(),(axisY+13.dp.toPx()).coerceAtMost(h-5.dp.toPx()),paint)}
                        }
                        if(y<=centerY+vertical+tick){
                            val p=py(y)
                            drawLine(grid,Offset(0f,p),Offset(w,p),.7.dp.toPx())
                            if(abs(y)>tick*.1)drawIntoCanvas{c->c.nativeCanvas.drawText(formatNumber(y),axisX+5.dp.toPx(),p-3.dp.toPx(),paint)}
                        }
                    }
                    if(px(0.0) in 0f..w)drawLine(axis,Offset(px(0.0),0f),Offset(px(0.0),h),1.2.dp.toPx())
                    if(py(0.0) in 0f..h)drawLine(axis,Offset(0f,py(0.0)),Offset(w,py(0.0)),1.2.dp.toPx())
                    drawIntoCanvas{c->c.nativeCanvas.drawText("x",w-14.dp.toPx(),axisY-5.dp.toPx(),paint);c.nativeCanvas.drawText("y",axisX+6.dp.toPx(),13.dp.toPx(),paint)}
                    plots.forEachIndexed{index,plot->
                        var previous:Offset?=null
                        plot.points.forEach{(x,y)->
                            val p=Offset(px(x),py(y))
                            if(!x.isFinite()||!y.isFinite()||abs(p.y)>h*20||abs(p.x)>w*20)previous=null
                            else{
                                previous?.let{last->if(abs(last.y-p.y)<h*.8f&&abs(last.x-p.x)<w*.8f)drawLine(series[index],last,p,2.2.dp.toPx())}
                                previous=p
                            }
                        }
                    }
                    trace?.let{(x,y)->
                        val p=Offset(px(x),py(y))
                        drawLine(axis,Offset(p.x,0f),Offset(p.x,h),1.dp.toPx())
                        drawLine(axis,Offset(0f,p.y),Offset(w,p.y),1.dp.toPx())
                        drawCircle(colors.primary,5.dp.toPx(),p)
                    }
                }
            }
            if(loading&&plots.isEmpty())CircularProgressIndicator(Modifier.align(Alignment.Center).size(28.dp),strokeWidth=2.dp)
            Column(Modifier.align(Alignment.TopEnd).padding(7.dp),verticalArrangement=Arrangement.spacedBy(5.dp)){
                PlotButton(Icons.Rounded.Add,"Zoom in"){range=(range/1.5).coerceAtLeast(.0001);trace=null}
                PlotButton(Icons.Rounded.Remove,"Zoom out"){range=(range*1.5).coerceAtMost(1e7);trace=null}
                PlotButton(Icons.Rounded.CenterFocusStrong,"Reset view"){range=if(mode==GraphMode.CARTESIAN)6.0 else 3.0;centerX=0.0;centerY=0.0;trace=null}
                PlotButton(Icons.Rounded.MyLocation,"Trace curve",tracing){tracing=!tracing;trace=null}
            }
        }
        Text(trace?.let{"x = "+formatNumber(it.first)+"    y = "+formatNumber(it.second)}?:if(tracing)"Tap a curve to inspect its coordinates" else "Drag to pan · Pinch to zoom",
            modifier=Modifier.padding(horizontal=4.dp),color=muted,style=MaterialTheme.typography.labelSmall,maxLines=1)
    }
}
private fun splitPlotPair(input:String):Pair<String,String>{
    var depth=0
    for(i in input.indices){
        val c=input[i]
        if(c=='(')depth++
        if(c==')')depth--
        if(c==','&&depth==0)return input.substring(0,i) to input.substring(i+1)
    }
    error("Enter x(t), y(t) separated by a comma")
}
@Composable
private fun PlotButton(icon:androidx.compose.ui.graphics.vector.ImageVector,description:String,active:Boolean=false,click:()->Unit){
    val c=MaterialTheme.colorScheme
    Surface(onClick=click,shape=RoundedCornerShape(12.dp),color=if(active)c.primaryContainer else c.surfaceContainerHigh,modifier=Modifier.size(36.dp)){
        Box(contentAlignment=Alignment.Center){Icon(icon,description,Modifier.size(19.dp),tint=if(active)c.onPrimaryContainer else c.onSurface)}
    }
}
@Composable
private fun GraphEditor(initial:String,mode:GraphMode,onSave:(String)->Unit,onDismiss:()->Unit){
    var draft by rememberSaveable{mutableStateOf(initial)}
    AlertDialog(onDismissRequest=onDismiss,title={Text("Functions")},text={
        Column(verticalArrangement=Arrangement.spacedBy(8.dp)){
            Text(when(mode){GraphMode.CARTESIAN->"One function of x per line, up to four.";GraphMode.PARAMETRIC->"One x(t), y(t) pair per line. t runs through one revolution.";GraphMode.POLAR->"One r(t) function per line. t runs through one revolution.";else->"Enter a function of x and y."},style=MaterialTheme.typography.bodySmall)
            OutlinedTextField(draft,{draft=it.take(1000)},modifier=Modifier.fillMaxWidth(),minLines=if(mode==GraphMode.SURFACE)1 else 3,maxLines=4,label={Text(if(mode==GraphMode.SURFACE)"z(x, y)" else "Expressions")})
        }
    },confirmButton={Button(onClick={onSave(draft.lines().filter{it.isNotBlank()}.take(if(mode==GraphMode.SURFACE)1 else 4).joinToString("\n"))}){Text("Plot")}},dismissButton={TextButton(onClick=onDismiss){Text("Cancel")}})
}

private data class Point3(val x:Double,val y:Double,val z:Double)
private data class Face(val points:List<Point3>,val depth:Double,val height:Double)
@Composable
private fun Graph3D(angle:Angle){
    var expression by rememberSaveable{mutableStateOf("sin(sqrt(x^2+y^2))")}
    var yaw by rememberSaveable{mutableStateOf(-.7)}
    var tilt by rememberSaveable{mutableStateOf(.65)}
    var domain by rememberSaveable{mutableStateOf(5.0)}
    var mesh by remember{mutableStateOf(emptyList<List<Point3>>())}
    var loading by remember{mutableStateOf(true)}
    var error by remember{mutableStateOf<String?>(null)}
    var editor by rememberSaveable{mutableStateOf(false)}
    LaunchedEffect(expression,domain,angle){
        loading=true
        delay(110)
        try{
            mesh=withContext(Dispatchers.Default){
                val e=Parser(expression.removePrefix("z=")).parse()
                List(37){i->List(37){j->
                    val x=-domain+2*domain*i/36;val y=-domain+2*domain*j/36
                    val z=runCatching{e.eval(mapOf("x" to Complex(x),"y" to Complex(y)),angle).real()}.getOrDefault(Double.NaN)
                    Point3(x,y,z)
                }}
            };error=null
        }catch(e:CancellationException){throw e}catch(e:Exception){error=e.message;mesh=emptyList()}
        finally{loading=false}
    }
    val c=MaterialTheme.colorScheme
    if(editor)GraphEditor(expression,GraphMode.SURFACE,{expression=it;editor=false},{editor=false})
    Column(Modifier.fillMaxSize(),verticalArrangement=Arrangement.spacedBy(7.dp)){
        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(15.dp)).background(c.surfaceContainerLow).clickable{editor=true}.padding(12.dp),verticalAlignment=Alignment.CenterVertically){
            Text("z = $expression",Modifier.weight(1f),style=MaterialTheme.typography.bodyMedium,maxLines=1,overflow=TextOverflow.Ellipsis)
            Icon(Icons.Rounded.Edit,"Edit surface",Modifier.size(20.dp),tint=c.primary)
        }
        error?.let{Text(it,color=c.error,style=MaterialTheme.typography.labelSmall)}
        Box(Modifier.weight(1f).fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(c.surfaceContainerLowest)){
            Canvas(Modifier.fillMaxSize().semantics{contentDescription=if(mesh.any{row->row.any{it.z.isFinite()}})"Rendered surface" else "Surface axes"}.pointerInput(Unit){detectTransformGestures{_,pan,zoom,_->
                yaw+=pan.x*.009;tilt=(tilt+pan.y*.009).coerceIn(-1.45,1.45);domain=(domain/zoom).coerceIn(.1,100.0)
            }}){
                val scale=min(size.width,size.height)*.30/domain
                fun project(p:Point3):Offset{
                    val xx=p.x*cos(yaw)-p.y*sin(yaw)
                    val yy=p.x*sin(yaw)+p.y*cos(yaw)
                    return Offset(size.width/2+(xx*scale).toFloat(),size.height/2+((yy*sin(tilt)-p.z.coerceIn(-domain*3,domain*3)*cos(tilt))*scale).toFloat())
                }
                val faces=mutableListOf<Face>()
                for(i in 0 until mesh.lastIndex)for(j in 0 until mesh[i].lastIndex){
                    val p=listOf(mesh[i][j],mesh[i+1][j],mesh[i+1][j+1],mesh[i][j+1])
                    if(p.all{it.z.isFinite()&&abs(it.z)<=domain*3}){
                        val depth=p.map{(it.x*sin(yaw)+it.y*cos(yaw))*cos(tilt)+it.z*sin(tilt)}.average()
                        faces.add(Face(p,depth,p.map{it.z}.average()))
                    }
                }
                val low=faces.minOfOrNull{it.height}?:0.0;val high=faces.maxOfOrNull{it.height}?:1.0
                faces.sortedBy{it.depth}.forEach{face->
                    val points=face.points.map(::project)
                    val path=Path().apply{moveTo(points[0].x,points[0].y);points.drop(1).forEach{lineTo(it.x,it.y)};close()}
                    val factor=((face.height-low)/(high-low).coerceAtLeast(1e-12)).toFloat()
                    drawPath(path,androidx.compose.ui.graphics.lerp(c.tertiaryContainer,c.primary,factor).copy(alpha=.93f))
                    points.indices.forEach{i->drawLine(c.onSurface.copy(alpha=.19f),points[i],points[(i+1)%points.size],.5.dp.toPx())}
                }
                val origin=project(Point3(0.0,0.0,0.0))
                val paint=Paint(Paint.ANTI_ALIAS_FLAG).apply{color=c.onSurfaceVariant.toArgb();textSize=12.dp.toPx()}
                listOf("x" to Point3(domain*1.3,0.0,0.0),"y" to Point3(0.0,domain*1.3,0.0),"z" to Point3(0.0,0.0,domain*1.3)).forEach{(label,p)->
                    val end=project(p);drawLine(c.outline,origin,end,1.5.dp.toPx())
                    drawIntoCanvas{it.nativeCanvas.drawText(label,end.x+4.dp.toPx(),end.y,paint)}
                }
            }
            if(loading&&mesh.isEmpty())CircularProgressIndicator(Modifier.align(Alignment.Center).size(28.dp),strokeWidth=2.dp)
            Column(Modifier.align(Alignment.TopEnd).padding(7.dp),verticalArrangement=Arrangement.spacedBy(5.dp)){
                PlotButton(Icons.Rounded.Add,"Zoom in"){domain=(domain/1.5).coerceAtLeast(.1)}
                PlotButton(Icons.Rounded.Remove,"Zoom out"){domain=(domain*1.5).coerceAtMost(100.0)}
                PlotButton(Icons.Rounded.CenterFocusStrong,"Reset view"){yaw=-.7;tilt=.65;domain=5.0}
            }
        }
        Text("Drag to rotate · Pinch to zoom   |   ±"+formatNumber(domain),style=MaterialTheme.typography.labelSmall,color=c.onSurfaceVariant,modifier=Modifier.padding(horizontal=4.dp))
    }
}
