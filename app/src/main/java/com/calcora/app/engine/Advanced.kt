package com.calcora.app.engine

import kotlin.math.*

private fun n(x:Double)=Expr.Num(formatNumber(x))
private fun b(op:Char,l:Expr,r:Expr)=Expr.Binary(op,l,r)
private fun f(name:String,x:Expr)=Expr.Fn(name,listOf(x))

/** Small, explicit symbolic rule set; not a general computer algebra system. */
fun Expr.derivative(variable:String="x"):Expr = when(this){
    is Expr.Num->n(0.0)
    is Expr.Symbol->n(if(name==variable)1.0 else 0.0)
    is Expr.Unary->when(op){'+'->child.derivative(variable);'-'->Expr.Unary('-',child.derivative(variable));'%'->b('/',child.derivative(variable),n(100.0));else->error("Symbolic derivative not supported for $op")}
    is Expr.Binary->{
        val u=left;val v=right;val du=u.derivative(variable);val dv=v.derivative(variable)
        when(op){
            '+','-'->b(op,du,dv)
            '*'->b('+',b('*',du,v),b('*',u,dv))
            '/'->b('/',b('-',b('*',du,v),b('*',u,dv)),b('^',v,n(2.0)))
            '^'->if(v is Expr.Num) b('*',b('*',v,b('^',u,n(v.text.toDouble()-1))),du)
                else b('*',this,b('+',b('*',dv,f("ln",u)),b('/',b('*',v,du),u)))
            else->error("Unsupported operation")
        }
    }
    is Expr.Fn->{
        val u=args.singleOrNull()?:error("Unsupported derivative")
        val outer=when(name){
            "sin"->f("cos",u);"cos"->Expr.Unary('-',f("sin",u))
            "tan"->b('/',n(1.0),b('^',f("cos",u),n(2.0)))
            "ln"->b('/',n(1.0),u);"log","log10"->b('/',n(1.0),b('*',u,n(ln(10.0))))
            "exp"->this;"sqrt"->b('/',n(1.0),b('*',n(2.0),this))
            "asin"->b('/',n(1.0),f("sqrt",b('-',n(1.0),b('^',u,n(2.0)))))
            "acos"->b('/',n(-1.0),f("sqrt",b('-',n(1.0),b('^',u,n(2.0)))))
            "atan"->b('/',n(1.0),b('+',n(1.0),b('^',u,n(2.0))))
            "sinh"->f("cosh",u);"cosh"->f("sinh",u)
            else->error("Symbolic derivative not supported for $name")
        }
        b('*',outer,u.derivative(variable))
    }
}.simplify()

fun Expr.simplify():Expr {
    val y=when(this) {
        is Expr.Unary->copy(child=child.simplify())
        is Expr.Binary->copy(left=left.simplify(),right=right.simplify())
        is Expr.Fn->copy(args=args.map{it.simplify()})
        else->this
    }
    if(y is Expr.Binary) {
        val l=y.left;val r=y.right
        val lv=(l as? Expr.Num)?.text?.toDoubleOrNull()
        val rv=(r as? Expr.Num)?.text?.toDoubleOrNull()
        return when {
            lv!=null&&rv!=null -> runCatching { val x=y.eval().real(); n(x) }.getOrDefault(y)
            y.op=='+'&&lv==0.0 -> r
            y.op in listOf('+','-')&&rv==0.0 -> l
            y.op=='*'&&(lv==0.0||rv==0.0) -> n(0.0)
            y.op=='*'&&lv==1.0 -> r
            y.op in listOf('*','/','^')&&rv==1.0 -> l
            y.op=='^'&&rv==0.0 -> n(1.0)
            else->y
        }
    }
    return y
}
fun Expr.function(angle:Angle=Angle.RAD): (Double)->Double = { x->eval(mapOf("x" to Complex(x)),angle).real() }
fun integrate(fn:(Double)->Double,a:Double,b:Double,intervals:Int=2048):Double{
    require(a.isFinite()&&b.isFinite()&&intervals in 2..100000&&intervals%2==0){"Invalid integration bounds"}
    if(a==b)return 0.0
    val h=(b-a)/intervals
    var s=fn(a)+fn(b)
    for(i in 1 until intervals)s+=(if(i%2==0)2.0 else 4.0)*fn(a+i*h)
    val result=s*h/3
    require(result.isFinite()){"Integral failed; check the interval"}
    return result
}
fun numericalDerivative(fn:(Double)->Double,x:Double):Double {
    val h=1e-5*max(1.0,abs(x))
    return (fn(x-2*h)-8*fn(x-h)+8*fn(x+h)-fn(x+2*h))/(12*h)
}
fun root(fn:(Double)->Double,lo:Double,hi:Double):Double{
    require(lo<hi&&lo.isFinite()&&hi.isFinite()){"Enter an increasing finite interval"}
    var a=lo;var b=hi;var fa=fn(a);val fb=fn(b)
    if(abs(fa)<1e-13)return a
    if(abs(fb)<1e-13)return b
    require(fa.sign!=fb.sign){"Bounds must bracket a sign-changing root"}
    repeat(100){
        val mid=a+(b-a)/2;val fm=fn(mid)
        if(abs(fm)<1e-12)return mid
        if(fm.sign==fa.sign){a=mid;fa=fm}else b=mid
    }
    val x=a+(b-a)/2
    require(abs(fn(x))<1e-7){"No verified root (possible discontinuity)"}
    return x
}
fun parseEquation(text:String):Expr {
    val parts=text.split("=")
    require(parts.size<=2){"Enter one equation"}
    return if(parts.size==1) Parser(text).parse() else Expr.Binary('-',Parser(parts[0]).parse(),Parser(parts[1]).parse())
}

typealias Matrix = List<List<Double>>
fun parseMatrix(raw:String):Matrix {
    val rows=raw.trim().split(';','\n').filter{it.isNotBlank()}.map { row ->
        row.trim().split(Regex("[,\\s]+")).filter{it.isNotBlank()}.map{Parser(it).parse().eval().real()}
    }
    require(rows.isNotEmpty()&&rows[0].isNotEmpty()&&rows.size<=20&&rows[0].size<=20&&rows.all{it.size==rows[0].size}){"Enter a rectangular matrix (up to 20 × 20)"}
    return rows
}
fun Matrix.transpose():Matrix=first().indices.map{j->indices.map{i->this[i][j]}}
fun Matrix.multiply(other:Matrix):Matrix{
    require(first().size==other.size){"Incompatible matrix sizes"}
    val t=other.transpose()
    return map{row->t.map{col->row.indices.sumOf{row[it]*col[it]}}}
}
fun Matrix.add(other:Matrix,subtract:Boolean=false):Matrix{
    require(size==other.size&&first().size==other.first().size){"Matrix sizes must match"}
    return indices.map{i->first().indices.map{j->this[i][j]+(if(subtract)-1 else 1)*other[i][j]}}
}
private data class Reduced(val rows:Matrix,val rank:Int,val det:Double)
private fun reduce(a:Matrix,pivotLimit:Int=a.first().size):Reduced {
    val m=a.map{it.toDoubleArray()};val r=a.size;val c=a.first().size
    var row=0;var determinant=1.0
    for(col in 0 until pivotLimit){
        if(row==r)break
        val best=(row until r).maxByOrNull{abs(m[it][col])}!!
        if(abs(m[best][col])<1e-10)continue
        if(best!=row){val t=m[best].copyOf();m[row].copyInto(m[best]);t.copyInto(m[row]);determinant=-determinant}
        val pivot=m[row][col];determinant*=pivot
        for(j in 0 until c)m[row][j]/=pivot
        for(i in 0 until r)if(i!=row){
            val q=m[i][col]
            for(j in 0 until c)m[i][j]-=q*m[row][j]
        }
        row++
    }
    return Reduced(m.map{values->values.map{if(abs(it)<1e-10)0.0 else it}},row,if(row<r)0.0 else determinant)
}
fun Matrix.rref():Matrix=reduce(this).rows
fun Matrix.rank():Int=reduce(this).rank
fun Matrix.determinant():Double {require(size==first().size){"A square matrix is required"};return reduce(this).det}
fun Matrix.inverse():Matrix {
    val n=size;require(n==first().size){"A square matrix is required"}
    val augmented=indices.map{i->this[i]+List(n){j->if(i==j)1.0 else 0.0}}
    val r=reduce(augmented,n);require(r.rank==n){"Matrix is singular"}
    return r.rows.map{it.drop(n)}
}
fun Matrix.formatMatrix()=joinToString("\n"){row->row.joinToString("    "){formatNumber(it)}}
fun vector(raw:String):List<Double> = raw.trim().split(Regex("[,\\s]+")).filter{it.isNotBlank()}.map{Parser(it).parse().eval().real()}.also{require(it.size in 1..10000){"Enter values"}}
fun dot(a:List<Double>,b:List<Double>):Double {require(a.size==b.size){"Vector sizes must match"};return a.indices.sumOf{a[it]*b[it]}}
fun cross(a:List<Double>,b:List<Double>):List<Double> {
    require(a.size==3&&b.size==3){"Cross product needs two 3D vectors"}
    return listOf(a[1]*b[2]-a[2]*b[1],a[2]*b[0]-a[0]*b[2],a[0]*b[1]-a[1]*b[0])
}
fun statistics(a:List<Double>):Map<String,Double>{
    require(a.isNotEmpty()){"Enter at least one number"}
    val s=a.sorted();val mean=a.average();val ss=a.sumOf{(it-mean).pow(2)}
    val median=if(s.size%2==0)(s[s.size/2-1]+s[s.size/2])/2 else s[s.size/2]
    return linkedMapOf("Count" to a.size.toDouble(),"Sum" to a.sum(),"Mean" to mean,"Median" to median,
        "Minimum" to s.first(),"Maximum" to s.last(),"Population σ" to sqrt(ss/a.size)).apply{
        if(a.size>1)put("Sample s",sqrt(ss/(a.size-1)))
    }
}
data class UnitDef(val name:String,val factor:Double,val offset:Double=0.0)
val unitCategories=linkedMapOf(
    "Length" to listOf(UnitDef("m",1.0),UnitDef("km",1000.0),UnitDef("cm",.01),UnitDef("mm",.001),UnitDef("in",.0254),UnitDef("ft",.3048),UnitDef("mi",1609.344)),
    "Mass" to listOf(UnitDef("kg",1.0),UnitDef("g",.001),UnitDef("mg",.000001),UnitDef("lb",.45359237),UnitDef("oz",.028349523125)),
    "Temperature" to listOf(UnitDef("°C",1.0,273.15),UnitDef("°F",5.0/9,255.3722222222222),UnitDef("K",1.0)),
    "Area" to listOf(UnitDef("m²",1.0),UnitDef("km²",1e6),UnitDef("cm²",1e-4),UnitDef("ft²",.09290304),UnitDef("acre",4046.8564224)),
    "Volume" to listOf(UnitDef("L",1.0),UnitDef("mL",.001),UnitDef("m³",1000.0),UnitDef("US gal",3.785411784)),
    "Speed" to listOf(UnitDef("m/s",1.0),UnitDef("km/h",1.0/3.6),UnitDef("mph",.44704),UnitDef("kn",.5144444444)),
    "Time" to listOf(UnitDef("s",1.0),UnitDef("min",60.0),UnitDef("h",3600.0),UnitDef("day",86400.0)),
    "Pressure" to listOf(UnitDef("Pa",1.0),UnitDef("kPa",1000.0),UnitDef("bar",100000.0),UnitDef("atm",101325.0),UnitDef("psi",6894.757293)),
    "Energy" to listOf(UnitDef("J",1.0),UnitDef("kJ",1000.0),UnitDef("cal",4.184),UnitDef("kWh",3.6e6),UnitDef("eV",1.602176634e-19)),
    "Angle" to listOf(UnitDef("rad",1.0),UnitDef("deg",PI/180),UnitDef("turn",2*PI))
)
fun convert(value:Double,from:UnitDef,to:UnitDef)=(value*from.factor+from.offset-to.offset)/to.factor

fun Expr.antiderivative(variable:String="x"):Expr {
    val x=Expr.Symbol(variable)
    fun constant(e:Expr):Boolean=when(e){
        is Expr.Num->true;is Expr.Symbol->e.name!=variable
        is Expr.Unary->constant(e.child);is Expr.Binary->constant(e.left)&&constant(e.right);is Expr.Fn->e.args.all{constant(it)}
    }
    if(constant(this))return b('*',this,x).simplify()
    return when(this){
        is Expr.Symbol->b('/',b('^',x,n(2.0)),n(2.0))
        is Expr.Unary->if(op=='-')Expr.Unary('-',child.antiderivative(variable)) else if(op=='+')child.antiderivative(variable) else error("Integration rule not available")
        is Expr.Binary->when{
            op=='+'||op=='-'->b(op,left.antiderivative(variable),right.antiderivative(variable))
            op=='*'&&constant(left)->b('*',left,right.antiderivative(variable))
            op=='*'&&constant(right)->b('*',right,left.antiderivative(variable))
            op=='/'&&constant(right)->b('/',left.antiderivative(variable),right)
            op=='/'&&constant(left)&&right==x->b('*',left,f("ln",f("abs",x)))
            op=='^'&&left==x&&right is Expr.Num->{
                val p=right.text.toDouble()
                if(p == -1.0)f("ln",f("abs",x)) else b('/',b('^',x,n(p+1)),n(p+1))
            }
            else->error("No symbolic rule for this integral; try definite integration")
        }
        is Expr.Fn->{
            val u=args.singleOrNull()?:error("No integration rule")
            val slope=u.derivative(variable).simplify()
            require(constant(slope)){"Only an affine function argument is supported"}
            val base=when(name){
                "sin"->Expr.Unary('-',f("cos",u));"cos"->f("sin",u)
                "exp"->this;"sinh"->f("cosh",u);"cosh"->f("sinh",u)
                else->error("No symbolic rule for $name")
            }
            b('/',base,slope)
        }
        is Expr.Num->b('*',this,x)
    }.simplify()
}
fun numericalLimit(fn:(Double)->Double,x:Double):Double{
    require(x.isFinite()){"Limit point must be finite"}
    val scale=max(1.0,abs(x))
    val h=scale*1e-5;val h2=scale*1e-6
    val left=fn(x-h2);val right=fn(x+h2)
    val prior=(fn(x-h)+fn(x+h))/2
    val value=(left+right)/2
    val tolerance=1e-4*max(1.0,abs(value))
    require(abs(left-right)<tolerance&&abs(prior-value)<tolerance){"No convergent two-sided limit detected"}
    return value
}
