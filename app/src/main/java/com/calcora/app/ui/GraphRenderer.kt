package com.calcora.app.ui

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.Path
import android.os.Build
import com.calcora.app.engine.*
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.util.Locale
import kotlin.math.*

internal data class GraphPalette(val background:Int,val grid:Int,val axis:Int,val text:Int,val series:IntArray)
internal data class SurfaceCamera(val yaw:Double=-.65,val tilt:Double=.65,val zoom:Double=1.0){
    fun rotate(dx:Float,dy:Float,scale:Float)=copy(yaw=(yaw+dx*.009)%(2*PI),tilt=(tilt+dy*.008).coerceIn(-1.45,1.45),zoom=(zoom*scale).coerceIn(.35,5.0))
}
private fun mix(a:Int,b:Int,f:Double):Int{
    val t=f.coerceIn(0.0,1.0)
    fun c(x:Int,y:Int)=(x+(y-x)*t).roundToInt()
    return Color.argb(c(Color.alpha(a),Color.alpha(b)),c(Color.red(a),Color.red(b)),c(Color.green(a),Color.green(b)),c(Color.blue(a),Color.blue(b)))
}
private fun alpha(c:Int,a:Int)=c and 0x00ffffff or (a shl 24)

internal class PlotRenderer {
    private val pen=Paint(Paint.ANTI_ALIAS_FLAG).apply{strokeCap=Paint.Cap.ROUND;strokeJoin=Paint.Join.ROUND}
    private val labels=Paint(Paint.ANTI_ALIAS_FLAG)
    private val number=DecimalFormat("0.######",DecimalFormatSymbols(Locale.US))
    private val science=DecimalFormat("0.##E0",DecimalFormatSymbols(Locale.US))
    private var cached:PlotGeometry?=null
    private data class Paths(val index:Int,val line:Path,val boundary:Path,val fill:Path,val points:FloatArray,val dashed:Boolean)
    private var paths=emptyList<Paths>()
    private var refX=0.0;private var refY=0.0;private var unit=1.0
    private var dashWidth=0f;private var dash:DashPathEffect?=null
    private fun label(v:Double,tick:Double):String{
        if(abs(v)<tick*1e-5)return "0"
        return if(abs(v)>=1e6||abs(v)<1e-4)science.format(v) else number.format(v)
    }
    private fun cache(g:PlotGeometry?){
        if(cached===g)return
        cached=g
        if(g==null){paths=emptyList();return}
        refX=g.bounds.centerX;refY=g.bounds.centerY;unit=max(g.bounds.width,1e-12)
        fun x(v:Double)=((v-refX)/unit).coerceIn(-1e5,1e5).toFloat()
        fun y(v:Double)=((refY-v)/unit).coerceIn(-1e5,1e5).toFloat()
        fun path(data:DoubleArray,close:Boolean):Path{
            val p=Path();var started=false;var i=0
            while(i+1<data.size){
                val a=data[i];val b=data[i+1]
                if(!a.isFinite()||!b.isFinite()){if(close&&started)p.close();started=false}
                else if(started)p.lineTo(x(a),y(b)) else {p.moveTo(x(a),y(b));started=true}
                i+=2
            }
            if(close&&started)p.close()
            return p
        }
        paths=g.curves.map{c->
            val border=Path();var i=0
            while(i+3<c.segments.size){border.moveTo(x(c.segments[i]),y(c.segments[i+1]));border.lineTo(x(c.segments[i+2]),y(c.segments[i+3]));i+=4}
            val pts=FloatArray(c.points.size){j->if(j%2==0)x(c.points[j])else y(c.points[j])}
            Paths(c.index,path(c.line,false),border,path(c.polygons,true),pts,c.strictBoundary)
        }
    }
    fun draw(canvas:Canvas,w:Float,h:Float,density:Float,view:Viewport,doc:GraphDocument,geometry:PlotGeometry?,palette:GraphPalette,trace:GraphTrace?=null){
        if(w<2||h<2)return
        cache(geometry)
        val scale=w/(2*view.halfWidth)
        val b=view.bounds(h.toDouble()/w)
        fun px(x:Double)=(w/2+(x-view.x)*scale).toFloat()
        fun py(y:Double)=(h/2-(y-view.y)*scale).toFloat()
        canvas.save();canvas.clipRect(0f,0f,w,h);canvas.drawColor(palette.background)
        val step=niceGraphTick(54*density/scale)
        val zeroX=px(0.0);val zeroY=py(0.0)
        labels.color=palette.text;labels.textSize=11*density
        pen.style=Paint.Style.STROKE;pen.strokeWidth=.65f*density;pen.color=palette.grid
        val xStart=ceil(b.left/step)*step;val yStart=ceil(b.bottom/step)*step
        // At most one tick per roughly 64dp, even at extreme zoom.
        if(doc.grid){
            for(i in 0..100){val x=xStart+i*step;if(x>b.right+step*1e-6)break;canvas.drawLine(px(x),0f,px(x),h,pen)}
            for(i in 0..100){val y=yStart+i*step;if(y>b.top+step*1e-6)break;canvas.drawLine(0f,py(y),w,py(y),pen)}
        }
        if(doc.axes){
            pen.color=palette.axis;pen.strokeWidth=1.15f*density
            if(zeroX in 0f..w)canvas.drawLine(zeroX,0f,zeroX,h,pen)
            if(zeroY in 0f..h)canvas.drawLine(0f,zeroY,w,zeroY,pen)
            val ly=(zeroY+15*density).coerceIn(min(14*density,h/2),max(h-5*density,h/2))
            for(i in 0..100){
                val x=xStart+i*step;if(x>b.right+step*1e-6)break
                val s=label(x,step);val p=px(x);val tw=labels.measureText(s)
                if(p-tw/2>=2*density&&p+tw/2<=w-2*density)canvas.drawText(s,p-tw/2,ly,labels)
            }
            for(i in 0..100){
                val y=yStart+i*step;if(y>b.top+step*1e-6)break
                if(abs(y)<step*1e-6&&zeroY in 0f..h)continue
                val s=label(y,step);val tw=labels.measureText(s);val p=py(y)
                val lx=(zeroX+6*density).coerceIn(min(4*density,w/2),max(w-tw-4*density,w/2))
                if(p in 12*density..h-3*density)canvas.drawText(s,lx,p,labels)
            }
        }
        if(geometry!=null&&paths.isNotEmpty()){
            val factor=(scale*unit).toFloat()
            if(factor.isFinite()&&factor>0){
                canvas.save();canvas.translate(px(refX),py(refY));canvas.scale(factor,factor)
                // Fill behind every line so overlaps do not obscure other series.
                for(p in paths){pen.color=alpha(palette.series[p.index%palette.series.size],43);pen.style=Paint.Style.FILL;canvas.drawPath(p.fill,pen)}
                val normalizedStroke=2.1f*density/factor
                pen.style=Paint.Style.STROKE;pen.strokeWidth=normalizedStroke
                for(p in paths){
                    pen.color=palette.series[p.index%palette.series.size]
                    canvas.drawPath(p.line,pen)
                    if(p.dashed){
                        if(dashWidth!=normalizedStroke){dashWidth=normalizedStroke;dash=DashPathEffect(floatArrayOf(normalizedStroke*3,normalizedStroke*2),0f)}
                        pen.pathEffect=dash
                    }
                    canvas.drawPath(p.boundary,pen);pen.pathEffect=null
                    if(p.points.isNotEmpty()){pen.strokeWidth=6*density/factor;canvas.drawPoints(p.points,pen);pen.strokeWidth=normalizedStroke}
                }
                canvas.restore()
            }
        }
        trace?.let{
            val x=px(it.x);val y=py(it.y)
            if(x.isFinite()&&y.isFinite()&&x in 0f..w&&y in 0f..h){
                pen.color=alpha(palette.axis,155);pen.style=Paint.Style.STROKE;pen.strokeWidth=1*density
                canvas.drawLine(x,0f,x,h,pen);canvas.drawLine(0f,y,w,y,pen)
                pen.color=palette.series[it.index%palette.series.size];pen.style=Paint.Style.FILL;canvas.drawCircle(x,y,5.5f*density,pen)
                pen.color=palette.background;canvas.drawCircle(x,y,2.3f*density,pen)
            }
        }
        canvas.restore()
    }
}

/** Reuses projected vertices, face order, path and paint. Rotation allocates no mesh objects. */
internal class SurfaceRenderer{
    private val paint=Paint(Paint.ANTI_ALIAS_FLAG).apply{strokeJoin=Paint.Join.ROUND}
    private val path=Path()
    private val label=Paint(Paint.ANTI_ALIAS_FLAG)
    private var cached:SurfaceGeometry?=null
    private var xs=doubleArrayOf();private var ys=doubleArrayOf();private var zs=doubleArrayOf()
    private var px=floatArrayOf();private var py=floatArrayOf();private var pz=floatArrayOf()
    private var vertices=intArrayOf();private var series=intArrayOf();private var order=intArrayOf()
    private var depths=floatArrayOf();private var tones=floatArrayOf()
    private var triangleCoordinates=floatArrayOf();private var triangleColors=intArrayOf();private var wireCoordinates=floatArrayOf()
    private var domain=1.0;private var zScale=1.0
    private fun prepare(g:SurfaceGeometry?){
        if(cached===g)return
        cached=g
        if(g==null){order=intArrayOf();return}
        domain=g.doc.domain.coerceAtLeast(1e-6)
        val n=g.meshes.sumOf{it.xs.size};val f=g.meshes.sumOf{it.faces.size/4}
        xs=DoubleArray(n);ys=DoubleArray(n);zs=DoubleArray(n);px=FloatArray(n);py=FloatArray(n);pz=FloatArray(n)
        vertices=IntArray(f*4);series=IntArray(f);order=IntArray(f){it};depths=FloatArray(f);tones=FloatArray(f)
        triangleCoordinates=FloatArray(f*12);triangleColors=IntArray(f*6);wireCoordinates=FloatArray(f*16)
        val finite=g.meshes.flatMap{it.zs.filter(Double::isFinite).map(::abs)}.sorted()
        zScale=max(domain*.35,finite.getOrElse((finite.size*.97).toInt().coerceAtMost(finite.lastIndex)){domain})
        var offset=0;var face=0
        for(m in g.meshes){
            for(i in m.xs.indices){xs[offset+i]=m.xs[i]/domain;ys[offset+i]=m.ys[i]/domain;zs[offset+i]=(m.zs[i]/zScale).coerceIn(-2.7,2.7)}
            for(i in m.faces.indices step 4){
                for(j in 0..3)vertices[face*4+j]=offset+m.faces[i+j]
                series[face]=m.index;tones[face]=((zs[vertices[face*4]]+zs[vertices[face*4+1]]+zs[vertices[face*4+2]]+zs[vertices[face*4+3]])/8+.5).coerceIn(0.0,1.0).toFloat()
                face++
            };offset+=m.xs.size
        }
    }
    private fun sort(lo:Int,hi:Int){
        if(lo>=hi)return
        var i=lo;var j=hi;val pivot=depths[order[(lo+hi) ushr 1]]
        while(i<=j){
            while(depths[order[i]]<pivot)i++
            while(depths[order[j]]>pivot)j--
            if(i<=j){val t=order[i];order[i]=order[j];order[j]=t;i++;j--}
        }
        if(lo<j)sort(lo,j);if(i<hi)sort(i,hi)
    }
    fun draw(canvas:Canvas,w:Float,h:Float,density:Float,camera:SurfaceCamera,doc:GraphDocument,g:SurfaceGeometry?,palette:GraphPalette){
        if(w<2||h<2)return
        prepare(g)
        canvas.save();canvas.clipRect(0f,0f,w,h);canvas.drawColor(palette.background)
        val cy=cos(camera.yaw);val sy=sin(camera.yaw);val ct=cos(camera.tilt);val st=sin(camera.tilt)
        val scale=min(w,h)*.30*camera.zoom
        fun sx(x:Double,y:Double)=(w*.5+(x*cy-y*sy)*scale).toFloat()
        fun yy(x:Double,y:Double,z:Double)=(h*.5+((x*sy+y*cy)*st-z*ct)*scale).toFloat()
        for(i in xs.indices){
            val y=xs[i]*sy+ys[i]*cy
            px[i]=sx(xs[i],ys[i]);py[i]=yy(xs[i],ys[i],zs[i]);pz[i]=(y*ct+zs[i]*st).toFloat()
        }
        paint.style=Paint.Style.STROKE;paint.strokeWidth=.8f*density;paint.color=palette.grid
        if(doc.grid){for(i in 0..8){val p=-1.0+i*.25
            canvas.drawLine(sx(p,-1.0),yy(p,-1.0,0.0),sx(p,1.0),yy(p,1.0,0.0),paint)
            canvas.drawLine(sx(-1.0,p),yy(-1.0,p,0.0),sx(1.0,p),yy(1.0,p,0.0),paint)
        }}
        if(doc.axes){
            paint.color=palette.axis;paint.strokeWidth=1.3f*density;label.color=palette.text;label.textSize=12*density
            fun axis(x:Double,y:Double,z:Double,s:String){val a=sx(x,y);val b=yy(x,y,z);canvas.drawLine(w/2,h/2,a,b,paint);canvas.drawText(s,a+4*density,b-4*density,label)}
            axis(1.2,0.0,0.0,"x");axis(0.0,1.2,0.0,"y");axis(0.0,0.0,1.35,"z")
        }
        for(i in order.indices){val k=i*4;depths[i]=(pz[vertices[k]]+pz[vertices[k+1]]+pz[vertices[k+2]]+pz[vertices[k+3]])*.25f}
        if(order.isNotEmpty())sort(0,order.lastIndex)
        if(doc.wireframe&&order.isNotEmpty()){
            // Group segments per series and submit one drawLines per mesh.
            var offset=0
            for(index in 0..2){
                val start=offset
                for(f in order){
                    if(series[f]!=index)continue
                    for(j in 0..3){
                        val a=vertices[f*4+j];val b=vertices[f*4+(j+1)%4]
                        wireCoordinates[offset++]=px[a];wireCoordinates[offset++]=py[a];wireCoordinates[offset++]=px[b];wireCoordinates[offset++]=py[b]
                    }
                }
                if(offset>start){paint.style=Paint.Style.STROKE;paint.strokeWidth=.8f*density;paint.color=palette.series[index%palette.series.size];canvas.drawLines(wireCoordinates,start,offset-start,paint)}
            }
        }else if(Build.VERSION.SDK_INT>=29&&canvas.isHardwareAccelerated&&order.isNotEmpty()){
            // Batch the sorted quads as triangles into a single native draw.
            // This avoids thousands of path commands per rotation frame.
            var coordinate=0;var colorIndex=0
            for(f in order){
                val k=f*4;val a=vertices[k];val b=vertices[k+1];val c=vertices[k+2];val d=vertices[k+3]
                val base=palette.series[series[f]%palette.series.size]
                val normal=((px[b]-px[a])*(py[d]-py[a])-(py[b]-py[a])*(px[d]-px[a]))
                val shaded=mix(palette.background,base,.42+tones[f]*.51+(if(normal>0).06 else 0.0))
                fun vertex(i:Int){triangleCoordinates[coordinate++]=px[i];triangleCoordinates[coordinate++]=py[i];triangleColors[colorIndex++]=shaded}
                vertex(a);vertex(b);vertex(c);vertex(a);vertex(c);vertex(d)
            }
            paint.style=Paint.Style.FILL;paint.color=Color.WHITE
            canvas.drawVertices(Canvas.VertexMode.TRIANGLES,triangleCoordinates.size,triangleCoordinates,0,null,0,triangleColors,0,null,0,0,paint)
        }else for(f in order){
            val k=f*4;val a=vertices[k];val b=vertices[k+1];val c=vertices[k+2];val d=vertices[k+3]
            path.rewind();path.moveTo(px[a],py[a]);path.lineTo(px[b],py[b]);path.lineTo(px[c],py[c]);path.lineTo(px[d],py[d]);path.close()
            val base=palette.series[series[f]%palette.series.size]
            if(doc.wireframe){paint.style=Paint.Style.STROKE;paint.strokeWidth=.75f*density;paint.color=base;canvas.drawPath(path,paint)}
            else{
                // Tone is cached; a screen-space normal adds a small lighting cue.
                val normal=((px[b]-px[a])*(py[d]-py[a])-(py[b]-py[a])*(px[d]-px[a]))
                val shaded=mix(palette.background,base,.46+tones[f]*.46+(if(normal>0) .06 else 0.0))
                paint.style=Paint.Style.FILL;paint.color=shaded;canvas.drawPath(path,paint)
                paint.style=Paint.Style.STROKE;paint.strokeWidth=.55f*density;paint.color=mix(shaded,base,.35);canvas.drawPath(path,paint)
            }
        }
        canvas.restore()
    }
}
