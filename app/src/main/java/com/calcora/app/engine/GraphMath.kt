package com.calcora.app.engine

import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlin.math.*
import org.apache.commons.math3.special.Erf
import org.apache.commons.math3.special.Gamma

/** Pure graph math, independent of Compose and Android rendering. */
enum class GraphKind(val label:String, val shortLabel:String) {
    CARTESIAN("Cartesian","2D"), PARAMETRIC("Parametric","Parametric"), POLAR("Polar","Polar"),
    IMPLICIT("Implicit / inequality","Implicit"), POINTS("Points / scatter","Points"), SURFACE("3D surface","3D")
}
data class GraphCurve(val expression:String, val visible:Boolean=true)
data class Viewport(val x:Double=0.0,val y:Double=0.0,val halfWidth:Double=6.0) {
    fun bounds(aspect:Double):GraphBounds {
        val hh=halfWidth*aspect.coerceIn(.03,30.0)
        return GraphBounds(x-halfWidth,x+halfWidth,y-hh,y+hh)
    }
    /** Anchor the world coordinate under the gesture centroid while zooming. */
    fun transform(width:Double,height:Double,anchorX:Double,anchorY:Double,dx:Double,dy:Double,zoom:Double):Viewport {
        if(width<=0||height<=0||!zoom.isFinite()||zoom<=0)return this
        val next=(halfWidth/zoom).coerceIn(1e-6,1e9)
        val old=2*halfWidth/width;val scale=2*next/width
        val ax=anchorX-width/2;val ay=anchorY-height/2
        return Viewport((x+ax*old-(ax+dx)*scale).coerceIn(-1e12,1e12),
            (y-ay*old+(ay+dy)*scale).coerceIn(-1e12,1e12),next)
    }
}
data class GraphBounds(val left:Double,val right:Double,val bottom:Double,val top:Double) {
    val width get()=right-left
    val height get()=top-bottom
    val centerX get()=(left+right)/2
    val centerY get()=(bottom+top)/2
    fun expanded(factor:Double)=GraphBounds(centerX-width*factor/2,centerX+width*factor/2,centerY-height*factor/2,centerY+height*factor/2)
    fun contains(other:GraphBounds)=left<=other.left&&right>=other.right&&bottom<=other.bottom&&top>=other.top
}
data class GraphDocument(
    val kind:GraphKind,
    val curves:List<GraphCurve>,
    val angle:Angle=Angle.RAD,
    val tMin:Double=0.0,val tMax:Double=2*PI,
    val domain:Double=5.0,
    val a:Double=1.0,val b:Double=1.0,val c:Double=1.0,
    val grid:Boolean=true,val axes:Boolean=true,val connectPoints:Boolean=false,
    val wireframe:Boolean=false,val quality:Int=1
) {
    val parameters get()=mapOf("a" to a,"b" to b,"c" to c)
    companion object {
        fun defaults(kind:GraphKind):GraphDocument {
            val expr=when(kind){
                GraphKind.CARTESIAN->listOf("sin(x)","x^2/4")
                GraphKind.PARAMETRIC->listOf("cos(t), sin(t)")
                GraphKind.POLAR->listOf("2*cos(3*t)")
                GraphKind.IMPLICIT->listOf("x^2+y^2=9","y>=x^2-2")
                GraphKind.POINTS->listOf("-3,1; -2,3; -1,2; 0,4; 1,3; 2,5; 3,4")
                GraphKind.SURFACE->listOf("sin(sqrt(x^2+y^2))")
            }
            return GraphDocument(kind,expr.map{GraphCurve(it)})
        }
    }
}
data class GraphPreset(val name:String,val kind:GraphKind,val expressions:List<String>)
val graphPresets=listOf(
    GraphPreset("Sine and parabola",GraphKind.CARTESIAN,listOf("sin(x)","x^2/4")),
    GraphPreset("Reciprocal and tangent",GraphKind.CARTESIAN,listOf("1/x","tan(x)")),
    GraphPreset("Exponential and logarithm",GraphKind.CARTESIAN,listOf("exp(x)","ln(x)")),
    GraphPreset("Damped waves",GraphKind.CARTESIAN,listOf("a*exp(-abs(x)/4)*cos(b*x)")),
    GraphPreset("Lissajous",GraphKind.PARAMETRIC,listOf("3*sin(3*t),2*cos(2*t)")),
    GraphPreset("Cycloid",GraphKind.PARAMETRIC,listOf("t-sin(t),1-cos(t)")),
    GraphPreset("Rose",GraphKind.POLAR,listOf("3*cos(5*t)")),
    GraphPreset("Cardioid",GraphKind.POLAR,listOf("2*(1+cos(t))")),
    GraphPreset("Circle and ellipse",GraphKind.IMPLICIT,listOf("x^2+y^2=9","x^2/16+y^2/4=1")),
    GraphPreset("Inequality region",GraphKind.IMPLICIT,listOf("y>=x^2-2","x^2+y^2<=16")),
    GraphPreset("Sample observations",GraphKind.POINTS,listOf("-3,1;-2,2;-1,1.5;0,3;1,3.5;2,4;3,5")),
    GraphPreset("Ripple surface",GraphKind.SURFACE,listOf("sin(sqrt(x^2+y^2))")),
    GraphPreset("Saddle",GraphKind.SURFACE,listOf("(x^2-y^2)/4")),
    GraphPreset("Gaussian hill",GraphKind.SURFACE,listOf("4*exp(-(x^2+y^2)/5)"))
)

/** Compiles an AST into primitive-double operations. No per-point maps, Complex objects,
 * parser passes or boxed argument lists in the common real-valued plotting path. */
fun interface RealGraphFunction { fun at(x:Double,y:Double,t:Double):Double }
private typealias UnaryOp=(Double)->Double
private fun realOp(op:UnaryOp,child:RealGraphFunction)=RealGraphFunction{x,y,t->op(child.at(x,y,t))}
fun compileGraphExpression(source:String,angle:Angle,variables:Set<String>,params:Map<String,Double> = emptyMap()):RealGraphFunction {
    val ast=Parser(source.trim()).parse()
    val ratio=if(angle==Angle.DEG)PI/180 else 1.0
    fun compile(e:Expr):RealGraphFunction=when(e){
        is Expr.Num->{val n=e.text.toDouble();RealGraphFunction{_,_,_->n}}
        is Expr.Symbol->when(e.name){
            "pi"->RealGraphFunction{_,_,_->PI}
            "e"->RealGraphFunction{_,_,_->E}
            "x","y","t"->{require(e.name in variables){"Variable ${e.name} is not available in this graph"};when(e.name){"x"->RealGraphFunction{x,_,_->x};"y"->RealGraphFunction{_,y,_->y};else->RealGraphFunction{_,_,t->t}}}
            else->{val value=params[e.name]?:error("Unknown graph variable: ${e.name}");RealGraphFunction{_,_,_->value}}
        }
        is Expr.Unary->{
            val child=compile(e.child)
            when(e.op){
                '+'->child
                '-'->RealGraphFunction{x,y,t->-child.at(x,y,t)}
                '%'->RealGraphFunction{x,y,t->child.at(x,y,t)*.01}
                '!'->RealGraphFunction{x,y,t->val n=child.at(x,y,t);if(n>=0&&n<=170&&n==floor(n))Gamma.gamma(n+1) else Double.NaN}
                else->error("Unknown operator")
            }
        }
        is Expr.Binary->{
            val l=compile(e.left);val r=compile(e.right)
            when(e.op){
                '+'->RealGraphFunction{x,y,t->l.at(x,y,t)+r.at(x,y,t)}
                '-'->RealGraphFunction{x,y,t->l.at(x,y,t)-r.at(x,y,t)}
                '*'->RealGraphFunction{x,y,t->l.at(x,y,t)*r.at(x,y,t)}
                '/'->RealGraphFunction{x,y,t->l.at(x,y,t)/r.at(x,y,t)}
                '^'->RealGraphFunction{x,y,t->l.at(x,y,t).pow(r.at(x,y,t))}
                else->error("Unknown operator")
            }
        }
        is Expr.Fn->{
            val args=e.args.map(::compile)
            val unary:UnaryOp?=when(e.name){
                "sin"->{u->sin(u*ratio)};"cos"->{u->cos(u*ratio)};"tan"->{u->tan(u*ratio)}
                "asin"->{u->asin(u)/ratio};"acos"->{u->acos(u)/ratio};"atan"->{u->atan(u)/ratio}
                "sinh"->::sinh;"cosh"->::cosh;"tanh"->::tanh
                "sqrt"->::sqrt;"cbrt"->{u->Math.cbrt(u)};"abs"->::abs;"ln"->::ln;"log","log10"->::log10
                "exp"->::exp;"gamma"->{u->Gamma.gamma(u)};"erf"->{u->Erf.erf(u)};"erfc"->{u->Erf.erfc(u)}
                "floor"->::floor;"ceil"->::ceil;"round"->::round;"sign"->::sign
                "re","conj"->{u->u};"im"->{_->0.0};"arg"->{u->if(u<0)PI/ratio else 0.0}
                else->null
            }
            if(unary!=null){
                require(args.size==1){"${e.name} needs one argument"}
                realOp(unary,args[0])
            }else{
                require(args.size==2){"${e.name} needs two arguments"}
                val l=args[0];val r=args[1]
                when(e.name){
                    "min"->RealGraphFunction{x,y,t->min(l.at(x,y,t),r.at(x,y,t))}
                    "max"->RealGraphFunction{x,y,t->max(l.at(x,y,t),r.at(x,y,t))}
                    "mod"->RealGraphFunction{x,y,t->l.at(x,y,t)%r.at(x,y,t)}
                    "atan2"->RealGraphFunction{x,y,t->atan2(l.at(x,y,t),r.at(x,y,t))/ratio}
                    "ncr","npr"->RealGraphFunction{x,y,t->
                        val n=l.at(x,y,t);val k=r.at(x,y,t)
                        if(n<0||k<0||k>n||n!=floor(n)||k!=floor(k)||n>10000) Double.NaN
                        else exp(Gamma.logGamma(n+1)-Gamma.logGamma(n-k+1)-(if(e.name=="ncr")Gamma.logGamma(k+1) else 0.0))
                    }
                    "gcd","lcm"->RealGraphFunction{x,y,t->
                        val n=l.at(x,y,t);val m=r.at(x,y,t)
                        if(n!=floor(n)||m!=floor(m)||abs(n)>1e15||abs(m)>1e15)Double.NaN else {
                            var a=abs(n.toLong());var b=abs(m.toLong());while(b!=0L){val rest=a%b;a=b;b=rest}
                            if(e.name=="gcd")a.toDouble() else if(a==0L)0.0 else abs(n/a*m)
                        }
                    }
                    else->error("Function ${e.name} is not supported for real graphing")
                }
            }
        }
    }
    return compile(ast)
}
private fun safeAt(fn:RealGraphFunction,x:Double=0.0,y:Double=0.0,t:Double=0.0):Double =
    try{fn.at(x,y,t).takeIf(Double::isFinite)?:Double.NaN}catch(_:ArithmeticException){Double.NaN}catch(_:IllegalArgumentException){Double.NaN}

fun splitGraphPair(raw:String):Pair<String,String>{
    var depth=0
    for(i in raw.indices){
        when(raw[i]){'('->depth++;')'->depth--;','->if(depth==0)return raw.substring(0,i).trim() to raw.substring(i+1).trim()}
    }
    error("Enter two expressions separated by a comma")
}
enum class Relation { EQUAL, LESS, GREATER, LESS_EQUAL, GREATER_EQUAL }
data class ImplicitFunction(val fn:RealGraphFunction,val relation:Relation) {
    fun inside(v:Double)=when(relation){Relation.LESS,Relation.LESS_EQUAL->v<=0.0;Relation.GREATER,Relation.GREATER_EQUAL->v>=0.0;else->false}
}
fun compileImplicit(raw:String,doc:GraphDocument):ImplicitFunction{
    val s=raw.replace("≤","<=").replace("≥",">=").replace("−","-").trim()
    var depth=0;var index=-1;var operator=""
    for(i in s.indices){
        when(s[i]){'('->depth++;')'->depth--}
        if(depth==0&&s[i] in "=<>"){index=i;operator=if(s.getOrNull(i+1)=='=')s.substring(i,i+2) else s[i].toString();break}
    }
    val relation=when(operator){"<"->Relation.LESS;">"->Relation.GREATER;"<="->Relation.LESS_EQUAL;">="->Relation.GREATER_EQUAL;else->Relation.EQUAL}
    val expression=if(index<0)s else "("+s.substring(0,index)+")-("+s.substring(index+operator.length)+")"
    return ImplicitFunction(compileGraphExpression(expression,doc.angle,setOf("x","y"),doc.parameters),relation)
}
fun cartesianFunction(raw:String,doc:GraphDocument):RealGraphFunction =
    compileGraphExpression(raw.trim().replace(Regex("^(?i)y\\s*=\\s*"),""),doc.angle,setOf("x"),doc.parameters)
fun surfaceFunction(raw:String,doc:GraphDocument):RealGraphFunction =
    compileGraphExpression(raw.trim().replace(Regex("^(?i)z\\s*=\\s*"),""),doc.angle,setOf("x","y"),doc.parameters)
fun parameterFunctions(raw:String,doc:GraphDocument):Pair<RealGraphFunction,RealGraphFunction>{
    val (x,y)=splitGraphPair(raw)
    fun strip(s:String,prefix:String)=s.replace(Regex("^(?i)"+prefix+"\\s*=\\s*"),"")
    return compileGraphExpression(strip(x,"x"),doc.angle,setOf("t"),doc.parameters) to compileGraphExpression(strip(y,"y"),doc.angle,setOf("t"),doc.parameters)
}
fun polarFunction(raw:String,doc:GraphDocument):RealGraphFunction =
    compileGraphExpression(raw.trim().replace(Regex("^(?i)r\\s*=\\s*"),""),doc.angle,setOf("t"),doc.parameters)
fun parseGraphPoints(source:String):DoubleArray{
    val rows=source.split(';','\n').map{it.trim()}.filter{it.isNotBlank()}
    require(rows.size in 1..500){"Enter 1–500 points separated by semicolons or new lines"}
    val result=DoubleArray(rows.size*2)
    for((i,row) in rows.withIndex()){
        val (x,y)=splitGraphPair(row.removePrefix("(").removeSuffix(")"))
        val xx=compileGraphExpression(x,Angle.RAD,emptySet()).at(0.0,0.0,0.0)
        val yy=compileGraphExpression(y,Angle.RAD,emptySet()).at(0.0,0.0,0.0)
        require(xx.isFinite()&&yy.isFinite()){"Point ${i+1} must have finite coordinates"}
        result[i*2]=xx;result[i*2+1]=yy
    }
    return result
}

/** Interleaved x,y arrays; NaN separates paths. Segment arrays contain x1,y1,x2,y2.
 * Polygons use NaN separators and are closed in the renderer. */
data class CurveGeometry(
    val index:Int,val line:DoubleArray=doubleArrayOf(),val segments:DoubleArray=doubleArrayOf(),
    val polygons:DoubleArray=doubleArrayOf(),val points:DoubleArray=doubleArrayOf(),
    val error:String?=null,val strictBoundary:Boolean=false
) {
    val hasData=points.isNotEmpty()||segments.isNotEmpty()||polygons.isNotEmpty()||line.any{it.isFinite()}
}
data class PlotGeometry(val doc:GraphDocument,val bounds:GraphBounds,val curves:List<CurveGeometry>,val sampledSpan:Double){
    val hasData=curves.any{it.hasData}
}
private class DBuffer(initial:Int=256){
    private var values=DoubleArray(initial);private var count=0
    fun add(v:Double){if(count==values.size)values=values.copyOf(values.size*2);values[count++]=v}
    fun point(x:Double,y:Double){add(x);add(y)}
    fun gap(){if(count>0&&values[count-1].isFinite())point(Double.NaN,Double.NaN)}
    fun array()=values.copyOf(count)
}

suspend fun sampleGraph(doc:GraphDocument,visible:GraphBounds,widthPx:Int,heightPx:Int):PlotGeometry{
    val context=currentCoroutineContext()
    val bounds=visible.expanded(if(doc.kind==GraphKind.IMPLICIT)1.45 else 2.0)
    val curves=doc.curves.take(8).mapIndexed { index,curve->
        context.ensureActive()
        if(!curve.visible||curve.expression.isBlank())return@mapIndexed CurveGeometry(index)
        try{
            when(doc.kind){
                GraphKind.CARTESIAN->{
                    val fn=cartesianFunction(curve.expression,doc)
                    val n=(widthPx*(if(doc.quality==2)1.8 else if(doc.quality==0).75 else 1.2)).toInt().coerceIn(320,2500)
                    val buffer=DBuffer(n*3)
                    val step=bounds.width/n
                    val tolerance=visible.height/max(120,heightPx)
                    fun emitSegment(x1:Double,y1:Double,x2:Double,y2:Double,depth:Int){
                        val mx=(x1+x2)/2;val my=safeAt(fn,x=mx)
                        val finite=y1.isFinite()&&y2.isFinite()&&my.isFinite()
                        val curvature=if(finite)abs(my-(y1+y2)/2) else Double.POSITIVE_INFINITY
                        val inView=finite&&(min(y1,min(y2,my))<bounds.top&&max(y1,max(y2,my))>bounds.bottom)
                        if(depth<4&&(!finite&&(y1.isFinite()||y2.isFinite()||my.isFinite())||inView&&curvature>tolerance*2.5)){
                            emitSegment(x1,y1,mx,my,depth+1)
                            emitSegment(mx,my,x2,y2,depth+1);return
                        }
                        // A large nonlinear jump at the finest subdivision is a discontinuity,
                        // not a line joining opposite sides of an asymptote.
                        val discontinuity=finite&&abs(y2-y1)>visible.height*1.6&&curvature>visible.height*.35
                        if(!finite||discontinuity){buffer.gap();if(y2.isFinite())buffer.point(x2,y2)}
                        else buffer.point(x2,y2)
                    }
                    var x=bounds.left;var y=safeAt(fn,x=x)
                    if(y.isFinite())buffer.point(x,y)
                    for(i in 1..n){
                        if(i%32==0)context.ensureActive()
                        val nx=bounds.left+step*i;val ny=safeAt(fn,x=nx)
                        if(!y.isFinite()&&ny.isFinite()){buffer.gap();buffer.point(nx,ny)}
                        else emitSegment(x,y,nx,ny,0)
                        x=nx;y=ny
                    }
                    CurveGeometry(index,line=buffer.array())
                }
                GraphKind.PARAMETRIC,GraphKind.POLAR->{
                    require(doc.tMin.isFinite()&&doc.tMax.isFinite()&&doc.tMin<doc.tMax){"Invalid parameter interval"}
                    val pair=if(doc.kind==GraphKind.PARAMETRIC)parameterFunctions(curve.expression,doc) else null
                    val polar=if(doc.kind==GraphKind.POLAR)polarFunction(curve.expression,doc) else null
                    val n=when(doc.quality){0->600;2->2400;else->1400}
                    val buffer=DBuffer(n*2+2)
                    for(i in 0..n){
                        if(i%64==0)context.ensureActive()
                        val t=doc.tMin+(doc.tMax-doc.tMin)*i/n
                        val ang=if(doc.angle==Angle.DEG)t*PI/180 else t
                        val x:Double;val y:Double
                        if(pair!=null){x=safeAt(pair.first,t=t);y=safeAt(pair.second,t=t)}
                        else{val r=safeAt(polar!!,t=t);x=r*cos(ang);y=r*sin(ang)}
                        if(x.isFinite()&&y.isFinite())buffer.point(x,y) else buffer.gap()
                    }
                    CurveGeometry(index,line=buffer.array())
                }
                GraphKind.POINTS->{val points=parseGraphPoints(curve.expression);CurveGeometry(index,line=if(doc.connectPoints)points else doubleArrayOf(),points=points)}
                GraphKind.IMPLICIT->sampleImplicit(index,compileImplicit(curve.expression,doc),bounds,widthPx,heightPx,doc.quality)
                GraphKind.SURFACE->CurveGeometry(index)
            }.let{if(!it.hasData)it.copy(error="No finite points in this view")else it}
        }catch(e:kotlinx.coroutines.CancellationException){throw e}catch(e:Exception){CurveGeometry(index,error=e.message?:"Invalid expression")}
    }
    return PlotGeometry(doc,bounds,curves,visible.width)
}

/** Marching triangles: shared edge interpolation, naturally handles saddle cells.
 * Fill polygons are clipped to the requested inequality on each triangle. */
private suspend fun sampleImplicit(index:Int,function:ImplicitFunction,b:GraphBounds,widthPx:Int,heightPx:Int,quality:Int):CurveGeometry{
    val ctx=currentCoroutineContext()
    val base=when(quality){0->64;2->144;else->96}
    val aspect=(heightPx.toDouble()/widthPx.coerceAtLeast(1)).coerceIn(.35,3.0)
    val nx=(base/sqrt(aspect)).toInt().coerceIn(40,180)
    val ny=(base*sqrt(aspect)).toInt().coerceIn(40,180)
    val dx=b.width/nx;val dy=b.height/ny
    val values=DoubleArray((nx+1)*(ny+1))
    fun at(i:Int,j:Int)=values[j*(nx+1)+i]
    for(j in 0..ny){ctx.ensureActive();for(i in 0..nx)values[j*(nx+1)+i]=safeAt(function.fn,b.left+i*dx,b.bottom+j*dy)}
    val paths=DBuffer(2048);val fills=DBuffer(2048)
    val fill=function.relation!=Relation.EQUAL
    val xs=DoubleArray(3);val ys=DoubleArray(3);val vs=DoubleArray(3)
    val ex=DoubleArray(3);val ey=DoubleArray(3)
    fun triangle(x0:Double,y0:Double,v0:Double,x1:Double,y1:Double,v1:Double,x2:Double,y2:Double,v2:Double){
        if(!v0.isFinite()||!v1.isFinite()||!v2.isFinite())return
        xs[0]=x0;xs[1]=x1;xs[2]=x2;ys[0]=y0;ys[1]=y1;ys[2]=y2;vs[0]=v0;vs[1]=v1;vs[2]=v2
        var count=0
        for(k in 0..2){
            val l=(k+1)%3;val a=vs[k];val c=vs[l]
            if((a<0)!=(c<0)||a==0.0&&c!=0.0||c==0.0&&a!=0.0){
                val t=(a/(a-c)).coerceIn(0.0,1.0)
                ex[count]=xs[k]+(xs[l]-xs[k])*t;ey[count]=ys[k]+(ys[l]-ys[k])*t;count++
            }
        }
        if(count>=2){paths.point(ex[0],ey[0]);paths.point(ex[1],ey[1])}
        if(fill){
            var added=0
            for(k in 0..2){
                val l=(k+1)%3;val inside=function.inside(vs[k]);val next=function.inside(vs[l])
                if(inside){fills.point(xs[k],ys[k]);added++}
                if(inside!=next){
                    val t=(vs[k]/(vs[k]-vs[l])).coerceIn(0.0,1.0)
                    fills.point(xs[k]+(xs[l]-xs[k])*t,ys[k]+(ys[l]-ys[k])*t);added++
                }
            }
            if(added>0)fills.gap()
        }
    }
    for(j in 0 until ny){
        ctx.ensureActive()
        var runStart=-1
        val y=b.bottom+j*dy
        fun flush(end:Int){
            if(runStart<0)return
            val x1=b.left+runStart*dx;val x2=b.left+end*dx
            fills.point(x1,y);fills.point(x2,y);fills.point(x2,y+dy);fills.point(x1,y+dy);fills.gap()
            runStart=-1
        }
        for(i in 0 until nx){
            val x=b.left+i*dx
            val a=at(i,j);val c=at(i+1,j);val d=at(i+1,j+1);val e=at(i,j+1)
            val finite=a.isFinite()&&c.isFinite()&&d.isFinite()&&e.isFinite()
            if(fill&&finite&&function.inside(a)&&function.inside(c)&&function.inside(d)&&function.inside(e)){
                // Merge adjacent filled cells into strips. Only boundary cells
                // need clipped triangles, dramatically reducing Path complexity.
                if(runStart<0)runStart=i
                continue
            }
            flush(i)
            if(finite&&((a>0&&c>0&&d>0&&e>0)||(a<0&&c<0&&d<0&&e<0)))continue
            triangle(x,y,a,x+dx,y,c,x+dx,y+dy,d)
            triangle(x,y,a,x+dx,y+dy,d,x,y+dy,e)
        }
        flush(nx)
    }
    return CurveGeometry(index,segments=paths.array(),polygons=fills.array(),strictBoundary=function.relation==Relation.LESS||function.relation==Relation.GREATER)
}

data class SurfaceMesh(val index:Int,val xs:DoubleArray,val ys:DoubleArray,val zs:DoubleArray,val faces:IntArray,val error:String?=null)
data class SurfaceGeometry(val doc:GraphDocument,val meshes:List<SurfaceMesh>){
    val hasData=meshes.any{it.faces.isNotEmpty()}
}
suspend fun sampleSurfaces(doc:GraphDocument):SurfaceGeometry{
    val ctx=currentCoroutineContext()
    val n=when(doc.quality){0->25;2->53;else->37}
    val meshes=doc.curves.take(3).mapIndexed{index,curve->
        if(!curve.visible||curve.expression.isBlank())return@mapIndexed SurfaceMesh(index,doubleArrayOf(),doubleArrayOf(),doubleArrayOf(),intArrayOf())
        try{
            val fn=surfaceFunction(curve.expression,doc)
            val xs=DoubleArray(n*n);val ys=DoubleArray(n*n);val zs=DoubleArray(n*n)
            for(i in 0 until n){ctx.ensureActive();for(j in 0 until n){
                val k=i*n+j;xs[k]=-doc.domain+2*doc.domain*i/(n-1);ys[k]=-doc.domain+2*doc.domain*j/(n-1)
                zs[k]=safeAt(fn,xs[k],ys[k])
            }}
            val faces=IntArray((n-1)*(n-1)*4);var count=0
            for(i in 0 until n-1)for(j in 0 until n-1){
                val a=i*n+j;val b=(i+1)*n+j;val c=b+1;val d=a+1
                // Do not bridge undefined regions.
                if(zs[a].isFinite()&&zs[b].isFinite()&&zs[c].isFinite()&&zs[d].isFinite()){
                    faces[count++]=a;faces[count++]=b;faces[count++]=c;faces[count++]=d
                }
            }
            SurfaceMesh(index,xs,ys,zs,faces.copyOf(count),if(count==0)"No finite surface in this domain" else null)
        }catch(e:kotlinx.coroutines.CancellationException){throw e}catch(e:Exception){SurfaceMesh(index,doubleArrayOf(),doubleArrayOf(),doubleArrayOf(),intArrayOf(),e.message?:"Invalid surface")}
    }
    return SurfaceGeometry(doc,meshes)
}

data class GraphTrace(val index:Int,val x:Double,val y:Double)
fun nearestGraphPoint(geometry:PlotGeometry,view:Viewport,width:Double,height:Double,px:Double,py:Double,preferred:Int?=null,compiled:Map<Int,RealGraphFunction> = emptyMap()):GraphTrace?{
    if(width<=0)return null
    val scale=2*view.halfWidth/width
    val tx=view.x+(px-width/2)*scale;val ty=view.y-(py-height/2)*scale
    var best=Double.POSITIVE_INFINITY;var result:GraphTrace?=null
    fun consider(index:Int,x:Double,y:Double){
        if(!x.isFinite()||!y.isFinite())return
        val d=(x-tx)*(x-tx)+(y-ty)*(y-ty)
        if(d<best){best=d;result=GraphTrace(index,x,y)}
    }
    for(curve in geometry.curves){
        if(preferred!=null&&curve.index!=preferred)continue
        if(geometry.doc.kind==GraphKind.CARTESIAN&&curve.hasData){
            val fn=compiled[curve.index]?:runCatching{cartesianFunction(geometry.doc.curves[curve.index].expression,geometry.doc)}.getOrNull()
            if(fn!=null)consider(curve.index,tx,safeAt(fn,x=tx))
        }else for(data in listOf(curve.line,curve.points,curve.segments)){
            var i=0;while(i+1<data.size){consider(curve.index,data[i],data[i+1]);i+=2}
        }
    }
    return result
}

fun niceGraphTick(target:Double):Double{
    val power=10.0.pow(floor(log10(target.coerceIn(1e-15,1e15))))
    return (when{target/power<=1->1.0;target/power<=2->2.0;target/power<=5->5.0;else->10.0})*power
}
fun fitGraphViewport(geometry:PlotGeometry,aspect:Double):Viewport?{
    val xs=mutableListOf<Double>();val ys=mutableListOf<Double>()
    for(c in geometry.curves)for(data in listOf(c.line,c.segments,c.points)){
        var i=0;while(i+1<data.size){
            val x=data[i];val y=data[i+1];if(x.isFinite()&&y.isFinite()){xs+=x;ys+=y};i+=2
        }
    }
    if(xs.isEmpty())return null
    // Ignore isolated extreme values near poles for a useful initial fit.
    xs.sort();ys.sort()
    val trim=if(geometry.doc.kind==GraphKind.CARTESIAN&&ys.size>100)(ys.size*.025).toInt()else 0
    val minX=if(geometry.doc.kind==GraphKind.CARTESIAN)geometry.bounds.centerX-geometry.sampledSpan/2 else xs.first()
    val maxX=if(geometry.doc.kind==GraphKind.CARTESIAN)geometry.bounds.centerX+geometry.sampledSpan/2 else xs.last()
    val minY=ys[trim];val maxY=ys[ys.lastIndex-trim]
    val span=max(maxX-minX,(maxY-minY)/aspect.coerceAtLeast(.05)).coerceIn(1e-5,1e9)
    return Viewport((minX+maxX)/2,(minY+maxY)/2,(span*.58).coerceIn(1e-6,1e9))
}

/** Bounded numeric root finder that rejects poles by checking the final residual. */
fun graphRoots(f:(Double)->Double,lo:Double,hi:Double,samples:Int=1200,maxResults:Int=40):List<Double>{
    require(lo.isFinite()&&hi.isFinite()&&lo<hi&&hi-lo<=1e9){"Enter a finite increasing interval"}
    val n=samples.coerceIn(100,5000);val step=(hi-lo)/n
    fun eval(x:Double)=runCatching{f(x)}.getOrDefault(Double.NaN)
    val roots=mutableListOf<Double>()
    fun add(x:Double){if(roots.size<maxResults&&roots.none{abs(it-x)<max(1e-8,step*.08)})roots+=x}
    var x0=lo;var y0=eval(x0);var previousY=Double.NaN
    if(y0.isFinite()&&abs(y0)<1e-10)add(x0)
    for(i in 1..n){
        if(roots.size>=maxResults)break
        val x1=if(i==n)hi else lo+i*step;val y1=eval(x1)
        if(y1.isFinite()&&abs(y1)<1e-10)add(x1)
        if(y0.isFinite()&&y1.isFinite()&&((y0<0)!=(y1<0))){
            var l=x0;var r=x1;var yl=y0;var bestX=if(abs(y0)<abs(y1))x0 else x1;var bestY=min(abs(y0),abs(y1))
            repeat(52){
                val mid=(l+r)/2;val ym=eval(mid)
                if(ym.isFinite()){
                    if(abs(ym)<bestY){bestX=mid;bestY=abs(ym)}
                    if((ym<0)==(yl<0)){l=mid;yl=ym}else r=mid
                }else{l=mid}
            }
            if(bestY<=max(1e-9,min(abs(y0),abs(y1))*1e-6))add(bestX)
        }
        if(previousY.isFinite()&&y0.isFinite()&&y1.isFinite()&&abs(y0)<abs(previousY)&&abs(y0)<abs(y1)){
            var l=x0-step;var r=x1
            repeat(42){
                val p=l+(r-l)/3;val q=r-(r-l)/3
                if(abs(eval(p))<abs(eval(q)))r=q else l=p
            }
            val root=(l+r)/2;val residual=abs(eval(root))
            if(residual<=max(1e-10,min(abs(previousY),abs(y1))*1e-8))add(root)
        }
        previousY=y0;x0=x1;y0=y1
    }
    return roots.sorted()
}
fun graphSlope(f:(Double)->Double,x:Double):Double{
    val h=max(1e-6,abs(x)*1e-6)
    return (f(x+h)-f(x-h))/(2*h)
}
fun graphIntegral(f:(Double)->Double,lo:Double,hi:Double):Double{
    require(lo.isFinite()&&hi.isFinite()&&lo<hi){"Invalid interval"}
    val n=2000;val h=(hi-lo)/n;var sum=0.0
    for(i in 0..n){val v=f(lo+i*h);require(v.isFinite()){"Integral encountered an undefined value"};sum+=v*when{ i==0||i==n->1; i%2==0->2;else->4}}
    return sum*h/3
}
