package com.calcora.app.ui

import android.graphics.Bitmap
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.*
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.calcora.app.engine.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.collect
import kotlin.math.*

@Composable
fun GraphScreen(@Suppress("UNUSED_PARAMETER") angle:Angle){
    val context=LocalContext.current
    val store=remember{GraphStore(context)}
    var selection by rememberSaveable{mutableStateOf(store.currentKind().name)}
    val kind=GraphKind.valueOf(selection)
    key(kind){
        GraphPane(store,kind){new->store.select(new);selection=new.name}
    }
}

@Composable
private fun GraphPane(store:GraphStore,kind:GraphKind,onSelect:(GraphKind)->Unit){
    val context=LocalContext.current
    val initial=remember{store.current(kind)}
    val docState=remember{mutableStateOf(initial.doc)}
    val view=remember{mutableStateOf(initial.view)}
    val camera=remember{mutableStateOf(initial.camera)}
    val doc by docState
    val is3D=kind==GraphKind.SURFACE
    val sampleDoc=remember(doc){doc.copy(grid=true,axes=true,wireframe=false)}
    val plot=remember{mutableStateOf<PlotGeometry?>(null)}
    val surface=remember{mutableStateOf<SurfaceGeometry?>(null)}
    val trace=remember{mutableStateOf<GraphTrace?>(null)}
    val plotRenderer=remember{PlotRenderer()}
    val surfaceRenderer=remember{SurfaceRenderer()}
    var canvasSize by remember{mutableStateOf(IntSize.Zero)}
    var sampling by remember{mutableStateOf(true)}
    var selected by rememberSaveable{mutableIntStateOf(0)}
    var tracing by rememberSaveable{mutableStateOf(false)}
    var focus by rememberSaveable{mutableStateOf(false)}
    var editor by rememberSaveable{mutableStateOf(false)}
    var settings by rememberSaveable{mutableStateOf(false)}
    var workspaces by rememberSaveable{mutableStateOf(false)}
    var analysis by rememberSaveable{mutableStateOf(false)}
    var exportMessage by remember{mutableStateOf<String?>(null)}
    val scope=rememberCoroutineScope()
    val colors=MaterialTheme.colorScheme
    val density=LocalDensity.current.density
    val series=remember(colors){
        val dark=colors.surface.red+colors.surface.green+colors.surface.blue<1.5f
        if(dark)listOf(colors.primary,colors.tertiary,Color(0xFF69BCA4),Color(0xFFE4A256),Color(0xFF9D8CE4),Color(0xFFEA8196),Color(0xFF5EA8E0),Color(0xFFB2B95D))
        else listOf(colors.primary,colors.tertiary,Color(0xFF13785F),Color(0xFF9C5508),Color(0xFF6A50B5),Color(0xFFBA3E61),Color(0xFF176DAB),Color(0xFF65751E))
    }
    val palette=remember(colors,series){GraphPalette(colors.surfaceContainerLowest.toArgb(),colors.outlineVariant.copy(alpha=1f).toArgb(),colors.outline.toArgb(),colors.onSurfaceVariant.toArgb(),series.map{it.toArgb()}.toIntArray())}
    val compiled=remember(doc){if(is3D||kind!=GraphKind.CARTESIAN)emptyMap() else doc.curves.mapIndexedNotNull{i,c->if(!c.visible)null else runCatching{i to cartesianFunction(c.expression,doc)}.getOrNull()}.toMap()}
    val latestCompiled=rememberUpdatedState(compiled)
    val selectedState=rememberUpdatedState(selected)
    var motion:Job? by remember{mutableStateOf<Job?>(null)}
    fun snapshot(name:String="")=GraphWorkspace(name,docState.value,view.value,camera.value)
    fun restore(w:GraphWorkspace){
        motion?.cancel()
        if(w.doc.kind==kind){docState.value=w.doc;view.value=w.view;camera.value=w.camera;trace.value=null;selected=0}
        else{store.saveCurrent(w);onSelect(w.doc.kind)}
    }
    fun zoom(factor:Double){
        motion?.cancel()
        motion=scope.launch{
            if(is3D){
                val start=camera.value;val end=(start.zoom*factor).coerceIn(.35,5.0)
                animate(start.zoom.toFloat(),end.toFloat(),animationSpec=tween(160)){value,_->camera.value=start.copy(zoom=value.toDouble())}
            }else{
                val start=view.value;val end=(start.halfWidth/factor).coerceIn(1e-6,1e9)
                animate(0f,1f,animationSpec=tween(180)){t,_->view.value=start.copy(halfWidth=exp(ln(start.halfWidth)+(ln(end)-ln(start.halfWidth))*t))}
            }
        }
    }
    fun reset(){motion?.cancel();view.value=Viewport(halfWidth=if(kind==GraphKind.CARTESIAN)6.0 else 5.0);camera.value=SurfaceCamera();trace.value=null}
    fun fit(){
        if(is3D){camera.value=SurfaceCamera();return}
        val g=plot.value?:return
        if(canvasSize.width>0){motion?.cancel();fitGraphViewport(g,canvasSize.height.toDouble()/canvasSize.width)?.let{view.value=it}}
    }
    fun inspect(p:Offset){
        val g=plot.value?:return
        if(g.doc!=docState.value.copy(grid=true,axes=true,wireframe=false))return
        val preferred=selectedState.value.takeIf{g.curves.getOrNull(it)?.hasData==true}
        trace.value=nearestGraphPoint(g,view.value,canvasSize.width.toDouble(),canvasSize.height.toDouble(),p.x.toDouble(),p.y.toDouble(),preferred,latestCompiled.value)
    }
    // Persist graph state after interaction settles, not during animation frames.
    LaunchedEffect(store,kind){
        snapshotFlow{Triple(docState.value,view.value,camera.value)}.collectLatest{(d,v,c)->
            delay(300);store.saveCurrent(GraphWorkspace("",d,v,c))
        }
    }
    DisposableEffect(store,kind){onDispose{store.saveCurrent(snapshot())}}
    LaunchedEffect(sampleDoc){trace.value=null}
    LaunchedEffect(sampleDoc,canvasSize){
        if(is3D){
            if(surface.value?.doc==sampleDoc)return@LaunchedEffect
            sampling=true
            surface.value=withContext(Dispatchers.Default){sampleSurfaces(sampleDoc)}
            sampling=false
        }else if(canvasSize.width>0&&canvasSize.height>0){
            val aspect=canvasSize.height.toDouble()/canvasSize.width
            snapshotFlow{view.value}.conflate().collect{v->
                val visible=v.bounds(aspect);val cache=plot.value
                val reusable=cache!=null&&cache.doc==sampleDoc&&when(kind){
                    GraphKind.CARTESIAN->cache.bounds.left<=visible.left&&cache.bounds.right>=visible.right&&visible.width/cache.sampledSpan in .6..1.45
                    GraphKind.IMPLICIT->cache.bounds.contains(visible)&&visible.width/cache.sampledSpan in .65..1.22
                    else->true
                }
                if(reusable){sampling=false;return@collect}
                sampling=true
                if(cache!=null)delay(24)
                // Conflate updates rather than cancelling work on every frame.
                // A long drag beyond the overscan still receives fresh geometry.
                val latest=view.value.bounds(aspect)
                plot.value=withContext(Dispatchers.Default){sampleGraph(sampleDoc,latest,(canvasSize.width/density*1.5f).toInt(),(canvasSize.height/density*1.5f).toInt())}
                sampling=false
            }
        }
    }
    val exporter=rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("image/png")){uri->
        if(uri!=null){
            val d=docState.value;val v=view.value;val c=camera.value
            val g=plot.value;val mesh=surface.value;val tr=trace.value
            val ratio=canvasSize.height.toDouble()/canvasSize.width.coerceAtLeast(1)
            scope.launch{
                exportMessage=try{
                    withContext(Dispatchers.IO){
                        val w=if(ratio>1) (1600/ratio).toInt().coerceAtLeast(200) else 1600
                        val h=if(ratio>1)1600 else (1600*ratio).toInt().coerceAtLeast(200)
                        val bitmap=Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888)
                        try{
                            val native=android.graphics.Canvas(bitmap);val den=w.toFloat()/canvasSize.width.coerceAtLeast(1)*density
                            if(d.kind==GraphKind.SURFACE)SurfaceRenderer().draw(native,w.toFloat(),h.toFloat(),den,c,d,mesh,palette)
                            else PlotRenderer().draw(native,w.toFloat(),h.toFloat(),den,v,d,g,palette,tr)
                            context.contentResolver.openOutputStream(uri)?.use{check(bitmap.compress(Bitmap.CompressFormat.PNG,100,it))}?:error("Unable to open destination")
                        }finally{bitmap.recycle()}
                    }
                    "Graph saved"
                }catch(e:Exception){"Couldn't save graph: "+(e.message?:"Unknown error")}
            }
        }
    }
    LaunchedEffect(exportMessage){if(exportMessage!=null){delay(3500);exportMessage=null}}
    val ready=if(is3D)surface.value?.let{it.doc==sampleDoc&&it.hasData}==true else plot.value?.let{it.doc==sampleDoc&&it.hasData}==true
    val errors=if(is3D)surface.value?.takeIf{it.doc==sampleDoc}?.meshes?.mapNotNull{m->m.error?.let{m.index to it}}.orEmpty()
        else plot.value?.takeIf{it.doc==sampleDoc}?.curves?.mapNotNull{c->c.error?.let{c.index to it}}.orEmpty()
    if(editor)GraphEditorDialog(doc,series,errors,{docState.value=it;selected=selected.coerceIn(0,(it.curves.size-1).coerceAtLeast(0));editor=false;trace.value=null},{editor=false})
    if(settings)GraphSettingsDialog(doc,view.value,{d,v->docState.value=d;view.value=v;settings=false;trace.value=null},{settings=false})
    if(workspaces)GraphWorkspaceDialog(kind,store,{name->store.save(snapshot(name))},{restore(it);workspaces=false},{workspaces=false})
    if(analysis)GraphAnalysisDialog(doc,selected,view.value,{analysis=false})
    BackHandler(focus){focus=false}
    @Composable fun Toolbar(){
        var menu by remember{mutableStateOf(false)}
        Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(3.dp)){
            Box(Modifier.weight(1f)){
                Surface(onClick={menu=true},shape=RoundedCornerShape(15.dp),color=colors.secondaryContainer,modifier=Modifier.fillMaxWidth().height(44.dp).semantics{contentDescription="Graph mode"}){
                    Row(Modifier.padding(horizontal=11.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.SpaceBetween){
                        Text(kind.shortLabel,fontWeight=FontWeight.SemiBold,maxLines=1,overflow=TextOverflow.Ellipsis,color=colors.onSecondaryContainer)
                        Icon(Icons.Rounded.ArrowDropDown,null,tint=colors.onSecondaryContainer)
                    }
                }
                DropdownMenu(expanded=menu,onDismissRequest={menu=false}){
                    GraphKind.entries.forEach{k->DropdownMenuItem(text={Text(k.label)},onClick={menu=false;onSelect(k)},trailingIcon={if(k==kind)Icon(Icons.Rounded.Check,null)})}
                }
            }
            GraphAction(doc.angle.name,Icons.Rounded.SyncAlt,{val a=if(doc.angle==Angle.RAD)Angle.DEG else Angle.RAD;val factor=if(a==Angle.DEG)180/PI else PI/180
                docState.value=doc.copy(angle=a,tMin=doc.tMin*factor,tMax=doc.tMax*factor)},text=doc.angle.name)
            GraphAction("Edit functions",Icons.Rounded.Edit,{editor=true})
            GraphAction("Graph workspaces",Icons.Rounded.FolderOpen,{workspaces=true})
            GraphAction("Graph settings",Icons.Rounded.Settings,{settings=true})
        }
    }
    @Composable fun Chips(vertical:Boolean){
        if(vertical){
            Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(6.dp)){
                doc.curves.forEachIndexed{i,c->CurveChip(c,series[i%series.size],i==selected,errors.any{it.first==i},Modifier.fillMaxWidth()){selected=i;trace.value=null}}
                OutlinedButton(onClick={editor=true},modifier=Modifier.fillMaxWidth()){Icon(Icons.Rounded.Add,null,Modifier.size(18.dp));Spacer(Modifier.width(5.dp));Text("Functions")}
            }
        }else{
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(6.dp),verticalAlignment=Alignment.CenterVertically){
                doc.curves.forEachIndexed{i,c->CurveChip(c,series[i%series.size],i==selected,errors.any{it.first==i},Modifier.widthIn(max=190.dp)){selected=i;trace.value=null}}
                GraphAction("Add or edit functions",Icons.Rounded.Add,{editor=true})
            }
        }
    }
    @Composable fun Controls(){
        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(2.dp),verticalAlignment=Alignment.CenterVertically){
            if(!is3D)GraphBottomAction("Trace curve","Trace",Icons.Rounded.MyLocation,{tracing=!tracing;if(!tracing)trace.value=null},Modifier.weight(1f),active=tracing)
            if(!is3D)GraphBottomAction("Analyze and table","Analyze",Icons.Rounded.Functions,{analysis=true},Modifier.weight(1f),enabled=doc.curves.any{it.visible})
            GraphBottomAction("Fit graph","Fit",Icons.Rounded.CenterFocusStrong,{fit()},Modifier.weight(1f),enabled=ready)
            if(is3D)GraphBottomAction("Toggle wireframe","Mesh",Icons.Rounded.GridOn,{docState.value=doc.copy(wireframe=!doc.wireframe)},Modifier.weight(1f),active=doc.wireframe)
            GraphBottomAction("Export graph","Export",Icons.Rounded.FileDownload,{exporter.launch("Calcora-graph.png")},Modifier.weight(1f),enabled=ready)
            GraphBottomAction(if(focus)"Exit full graph" else "Full graph",if(focus)"Exit" else "Full",if(focus)Icons.Rounded.FullscreenExit else Icons.Rounded.Fullscreen,{focus=!focus},Modifier.weight(1f))
        }
    }
    @Composable fun Status(){
        val tr by trace
        val message=exportMessage?:errors.firstOrNull()?.let{(i,e)->"Function ${i+1}: $e"}
        // Keep the same measured height when the trace value appears. Otherwise
        // the viewport jumps under a finger and invalidates the sampled cache.
        Box(Modifier.fillMaxWidth().height(36.dp),contentAlignment=Alignment.CenterStart){
            if(tr!=null&&!is3D){
                val value=tr!!
                Surface(shape=RoundedCornerShape(12.dp),color=colors.surfaceContainerLow,modifier=Modifier.fillMaxSize().testTag("trace-readout")){
                    Box(Modifier.padding(horizontal=10.dp),contentAlignment=Alignment.CenterStart){
                        Text("x = ${formatNumber(value.x)}    y = ${formatNumber(value.y)}",style=MaterialTheme.typography.labelMedium,color=series[value.index%series.size],maxLines=2,overflow=TextOverflow.Ellipsis)
                    }
                }
            }else if(message!=null)Text(message,Modifier.padding(horizontal=4.dp),style=MaterialTheme.typography.labelSmall,color=if(exportMessage!=null)colors.primary else colors.error,maxLines=2,overflow=TextOverflow.Ellipsis)
            else if(!focus)Text(if(is3D)"Drag to rotate · Pinch to zoom" else if(tracing)"Drag the chart to inspect the selected curve" else "Drag to pan · Pinch to zoom",Modifier.padding(horizontal=4.dp),style=MaterialTheme.typography.labelSmall,color=colors.onSurfaceVariant,maxLines=2,overflow=TextOverflow.Ellipsis)
        }
    }
    @Composable fun Chart(modifier:Modifier){
        Box(modifier.clip(RoundedCornerShape(22.dp)).background(colors.surfaceContainerLowest)){
            Canvas(Modifier.fillMaxSize().onSizeChanged{canvasSize=it}.testTag("graph-canvas")
                .semantics{contentDescription=if(ready){if(is3D)"Rendered surface" else "Plotted functions"}else "Graph axes"}
                .pointerInput(kind,tracing){
                    awaitEachGesture{
                        val down=awaitFirstDown(requireUnconsumed=false)
                        motion?.cancel();motion=null
                        var point=down.position;var velocity=Offset.Zero;var last=down.uptimeMillis
                        var panned=false;var multi=false
                        if(tracing&&!is3D)inspect(point)
                        do{
                            val event=awaitPointerEvent()
                            val count=event.changes.count{it.pressed}
                            if(count==0)break
                            val centroid=event.calculateCentroid(useCurrent=false)
                            val pan=event.calculatePan();val z=event.calculateZoom()
                            if(count>1)multi=true
                            if(is3D){
                                camera.value=camera.value.rotate(pan.x,pan.y,z)
                            }else if(tracing&&count==1&&!multi){
                                point=event.changes.first{it.pressed}.position;inspect(point)
                            }else if(centroid!=Offset.Unspecified){
                                view.value=view.value.transform(size.width.toDouble(),size.height.toDouble(),centroid.x.toDouble(),centroid.y.toDouble(),pan.x.toDouble(),pan.y.toDouble(),z.toDouble())
                                val now=event.changes.first().uptimeMillis
                                val dt=(now-last).coerceAtLeast(1)
                                if(count==1){velocity=velocity*.68f+pan*(.32f*1000f/dt.toFloat());panned=panned||pan.getDistance()>1}
                                last=now
                            }
                            event.changes.forEach{if(it.pressed)it.consume()}
                        }while(event.changes.any{it.pressed})
                        // A short, bounded inertial glide for a one-finger pan; no
                        // re-sampling on each frame due to the overscanned cache.
                        if(!is3D&&!tracing&&!multi&&panned&&velocity.getDistance()>170){
                            val w=size.width.toDouble();val h=size.height.toDouble()
                            val vx=velocity.x.coerceIn(-1800f,1800f);val vy=velocity.y.coerceIn(-1800f,1800f)
                            motion=scope.launch{
                                var previous=withFrameNanos{it}
                                var elapsed=0.0
                                while(elapsed<.34){
                                    val now=withFrameNanos{it};val dt=((now-previous)/1e9).coerceIn(0.0,.05);previous=now;elapsed+=dt
                                    val decay=exp(-elapsed*9)
                                    view.value=view.value.transform(w,h,w/2,h/2,vx*decay*dt,vy*decay*dt,1.0)
                                }
                            }
                        }
                    }
                }){
                drawIntoCanvas{canvas->
                    if(is3D)surfaceRenderer.draw(canvas.nativeCanvas,size.width,size.height,density,camera.value,doc,surface.value,palette)
                    else plotRenderer.draw(canvas.nativeCanvas,size.width,size.height,density,view.value,doc,plot.value,palette,trace.value)
                }
            }
            if(sampling&&!ready)CircularProgressIndicator(Modifier.align(Alignment.Center).size(30.dp),strokeWidth=3.dp)
            if(!ready&&!sampling)Text("No graph to display",Modifier.align(Alignment.Center).padding(12.dp),style=MaterialTheme.typography.bodyMedium,color=colors.onSurfaceVariant)
            Column(Modifier.align(Alignment.TopEnd).padding(8.dp).clip(RoundedCornerShape(18.dp)).background(colors.surfaceContainerHigh.copy(alpha=.92f)),horizontalAlignment=Alignment.CenterHorizontally){
                GraphAction("Zoom in",Icons.Rounded.Add,{zoom(1.45)})
                HorizontalDivider(Modifier.width(24.dp),color=colors.outlineVariant)
                GraphAction("Zoom out",Icons.Rounded.Remove,{zoom(1/1.45)})
                HorizontalDivider(Modifier.width(24.dp),color=colors.outlineVariant)
                GraphAction("Reset graph",Icons.Rounded.Refresh,{reset()})
            }
            if(is3D)Text("±${formatNumber(doc.domain)}  x / y",Modifier.align(Alignment.BottomStart).padding(12.dp),style=MaterialTheme.typography.labelSmall,color=colors.onSurfaceVariant)
        }
    }
    BoxWithConstraints(Modifier.fillMaxSize().padding(horizontal=10.dp).padding(bottom=8.dp)){
        val wide=!focus&&maxWidth>=520.dp&&(maxWidth>maxHeight*1.1f||maxWidth>=720.dp)
        val sidebarWidth=if(maxWidth>=840.dp)320.dp else 265.dp
        if(wide){
            Row(Modifier.fillMaxSize(),horizontalArrangement=Arrangement.spacedBy(10.dp)){
                Column(Modifier.width(sidebarWidth).fillMaxHeight(),verticalArrangement=Arrangement.spacedBy(8.dp)){
                    Toolbar()
                    Box(Modifier.weight(1f)){Chips(true)}
                    Status();Controls()
                }
                Chart(Modifier.weight(1f).fillMaxHeight())
            }
        }else{
            Column(Modifier.fillMaxSize(),verticalArrangement=Arrangement.spacedBy(6.dp)){
                if(!focus){Toolbar();Chips(false)}
                Chart(Modifier.weight(1f).fillMaxWidth())
                if(!focus||tracing||exportMessage!=null||errors.isNotEmpty())Status();Controls()
            }
        }
    }
}

@Composable
internal fun GraphAction(label:String,icon:ImageVector,onClick:()->Unit,active:Boolean=false,enabled:Boolean=true,text:String?=null){
    val colors=MaterialTheme.colorScheme
    Surface(onClick=onClick,enabled=enabled,shape=RoundedCornerShape(14.dp),color=if(active)colors.secondaryContainer else Color.Transparent,
        modifier=Modifier.size(width=if(text==null)44.dp else 48.dp,height=44.dp).semantics{contentDescription=label}){
        Box(contentAlignment=Alignment.Center){
            val tint=if(!enabled)colors.onSurface.copy(alpha=.35f)else if(active)colors.onSecondaryContainer else colors.onSurfaceVariant
            if(text!=null)Text(text,style=MaterialTheme.typography.labelLarge,color=tint,fontWeight=FontWeight.SemiBold)
            else Icon(icon,null,Modifier.size(22.dp),tint=tint)
        }
    }
}
@Composable
private fun CurveChip(curve:GraphCurve,color:Color,selected:Boolean,error:Boolean,modifier:Modifier,onClick:()->Unit){
    val colors=MaterialTheme.colorScheme
    Surface(onClick=onClick,shape=RoundedCornerShape(14.dp),color=if(selected)colors.secondaryContainer else colors.surfaceContainerLow,modifier=modifier.height(42.dp)){
        Row(Modifier.padding(horizontal=12.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(8.dp)){
            Box(Modifier.size(9.dp).clip(CircleShape).background(if(curve.visible)color else colors.outlineVariant))
            Text(curve.expression.ifBlank{"Empty function"},style=MaterialTheme.typography.bodyMedium,color=if(!curve.visible)colors.outline else if(selected)colors.onSecondaryContainer else colors.onSurface,maxLines=1,overflow=TextOverflow.Ellipsis,modifier=Modifier.weight(1f,false))
            if(error)Icon(Icons.Rounded.ErrorOutline,null,Modifier.size(16.dp),tint=colors.error)
        }
    }
}

@Composable
private fun GraphBottomAction(label:String,caption:String,icon:ImageVector,onClick:()->Unit,modifier:Modifier,active:Boolean=false,enabled:Boolean=true){
    val c=MaterialTheme.colorScheme
    Surface(onClick=onClick,enabled=enabled,shape=RoundedCornerShape(14.dp),color=if(active)c.secondaryContainer else Color.Transparent,
        modifier=modifier.height(52.dp).semantics{contentDescription=label}){
        Column(horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.Center){
            val tint=if(!enabled)c.onSurface.copy(alpha=.35f)else if(active)c.onSecondaryContainer else c.onSurfaceVariant
            Icon(icon,null,Modifier.size(21.dp),tint=tint)
            Spacer(Modifier.height(2.dp))
            Text(caption,style=MaterialTheme.typography.labelSmall,color=tint,maxLines=1,overflow=TextOverflow.Ellipsis)
        }
    }
}
