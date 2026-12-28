package com.calcora.app.engine

import kotlin.math.*
import java.math.BigInteger
import org.apache.commons.math3.analysis.solvers.LaguerreSolver
import org.apache.commons.math3.distribution.*
import org.apache.commons.math3.linear.*
import org.apache.commons.math3.stat.regression.SimpleRegression
import org.apache.commons.math3.special.Gamma

// Univariate polynomials, stored in ascending coefficient order.
class Polynomial private constructor(raw:List<Double>){
    val c=raw.dropLastWhile{abs(it)<1e-12}.ifEmpty{listOf(0.0)}
    val degree get()=c.size-1
    private fun at(i:Int)=c.getOrElse(i){0.0}
    operator fun plus(b:Polynomial)=of(List(max(c.size,b.c.size)){at(it)+b.at(it)})
    operator fun minus(b:Polynomial)=this+b.scale(-1.0)
    operator fun times(b:Polynomial):Polynomial{
        require(degree+b.degree<=50){"Polynomial degree limit is 50"}
        return of(List(degree+b.degree+1){k->(0..k).sumOf{at(it)*b.at(k-it)}})
    }
    fun scale(v:Double)=of(c.map{it*v})
    fun pow(p:Int):Polynomial{require(p in 0..50);var a=of(listOf(1.0));repeat(p){a=a*this};return a}
    fun value(x:Double)=c.asReversed().fold(0.0){a,b->a*x+b}
    fun roots():List<Complex>{
        require(degree in 1..20){"Root finder supports degrees 1–20"}
        return LaguerreSolver().solveAllComplex(c.toDoubleArray(),0.0).map{Complex(it.real,it.imaginary)}
    }
    fun divideLinear(root:Double):Pair<Polynomial,Double>{
        require(degree>0)
        val q=DoubleArray(degree);q[degree-1]=c.last()
        for(i in degree-2 downTo 0)q[i]=c[i+1]+root*q[i+1]
        return of(q.toList()) to (c[0]+root*q[0])
    }
    fun text():String {
        if(c.all{abs(it)<1e-12})return "0"
        return (degree downTo 0).filter{abs(c[it])>=1e-12}.mapIndexed{index,i->
            val amount=abs(c[i])
            val term=when(i){0->formatNumber(amount);1->(if(amount==1.0)"" else formatNumber(amount)+"*")+"x";else->(if(amount==1.0)"" else formatNumber(amount)+"*")+"x^"+i}
            (if(c[i]<0) (if(index==0)"-" else " - ") else if(index==0)"" else " + ")+term
        }.joinToString("")
    }
    companion object{
        fun of(c:List<Double>)=Polynomial(c)
        fun from(e:Expr):Polynomial=when(e){
            is Expr.Num->of(listOf(e.text.toDouble()))
            is Expr.Symbol->if(e.name=="x")of(listOf(0.0,1.0))else of(listOf(e.eval().real()))
            is Expr.Unary->if(e.op=='-')from(e.child).scale(-1.0)else if(e.op=='+')from(e.child)else error("Not a polynomial")
            is Expr.Binary->{val a=from(e.left);val b=from(e.right)
                when(e.op){'+'->a+b;'-'->a-b;'*'->a*b;'/'->{require(b.degree==0&&b.c[0]!=0.0){"Denominator must be constant"};a.scale(1/b.c[0])}
                    '^'->{require(b.degree==0&&b.c[0]%1==0.0&&b.c[0] in 0.0..50.0){"Exponent must be a nonnegative integer"};a.pow(b.c[0].toInt())}
                    else->error("Not a polynomial")}}
            is Expr.Fn->of(listOf(e.eval().real()))
        }
    }
}
fun factorPolynomial(p:Polynomial):String{
    if(p.degree==0)return p.text()
    var remaining=p
    val factors=mutableListOf<String>()
    for(root in p.roots()){
        if(abs(root.im)>1e-7||remaining.degree==0)continue
        val nearest=round(root.re)
        val r=if(abs(root.re-nearest)<1e-7)nearest else root.re
        val(q,rem)=remaining.divideLinear(r)
        if(abs(rem)>1e-6*max(1.0,remaining.c.maxOf{abs(it)}))continue
        remaining=q
        factors+=when{abs(r)<1e-10->"x";r>0->"(x - ${formatNumber(r)})";else->"(x + ${formatNumber(-r)})"}
    }
    if(factors.isEmpty())return p.text()
    if(remaining.degree>0)factors.add(0,"(${remaining.text()})")
    else if(abs(remaining.c[0]-1.0)>1e-10)factors.add(0,formatNumber(remaining.c[0]))
    return factors.joinToString(" × ")
}

fun Matrix.asRealMatrix()=MatrixUtils.createRealMatrix(map{it.toDoubleArray()}.toTypedArray())
fun Matrix.eigensystem():String{
    require(size==first().size){"A square matrix is required"}
    val decomposition=EigenDecomposition(asRealMatrix())
    return indices.joinToString("\n"){i->
        val value=Complex(decomposition.getRealEigenvalue(i),decomposition.getImagEigenvalue(i))
        val vector=if(abs(value.im)<1e-10)decomposition.getEigenvector(i)?.toArray()?.joinToString(", "){formatNumber(it)} else null
        "λ${i+1} = ${value.format()}"+(vector?.let{"\nv = [$it]"}?:"")
    }
}
fun Matrix.svdSummary():String{
    val d=SingularValueDecomposition(asRealMatrix())
    return "Singular values: "+d.singularValues.joinToString(", "){formatNumber(it)}+"\nRank: ${d.rank}\nCondition: ${formatNumber(d.conditionNumber)}"
}

fun regression(x:List<Double>,y:List<Double>):String{
    require(x.size==y.size&&x.size>=2){"Both datasets need the same length (at least two points)"}
    val r=SimpleRegression(true)
    x.indices.forEach{r.addData(x[it],y[it])}
    require(r.slope.isFinite()){"Independent values must vary"}
    return "y = ${formatNumber(r.intercept)} + ${formatNumber(r.slope)}x\nr = ${formatNumber(r.r)}\nR² = ${formatNumber(r.rSquare)}\nSlope: ${formatNumber(r.slope)}\nIntercept: ${formatNumber(r.intercept)}"
}
fun distribution(kind:String,op:String,p1:Double,p2:Double,x:Double):Double{
    require(x.isFinite()&&p1.isFinite()&&p2.isFinite())
    if(kind=="Binomial"||kind=="Poisson"){
        val d:IntegerDistribution=if(kind=="Binomial"){
            require(p1 in 0.0..100000.0&&p1%1==0.0&&p2 in 0.0..1.0){"Enter integer trials and probability in [0,1]"}
            BinomialDistribution(p1.toInt(),p2)
        }else {require(p1>0){"Mean must be positive"};PoissonDistribution(p1)}
        return when(op){"Density / PMF"->if(x%1==0.0&&x in Int.MIN_VALUE.toDouble()..Int.MAX_VALUE.toDouble())d.probability(x.toInt()) else 0.0
            "Cumulative probability"->d.cumulativeProbability(floor(x).toInt())
            else->{require(x>0&&x<1){"Enter probability between 0 and 1"};d.inverseCumulativeProbability(x).toDouble()}}
    }
    val d:RealDistribution=when(kind){
        "Normal"->NormalDistribution(p1,p2)
        "Student t"->TDistribution(p1)
        "Chi-square"->ChiSquaredDistribution(p1)
        "F"->FDistribution(p1,p2)
        "Exponential"->ExponentialDistribution(p1)
        "Uniform"->UniformRealDistribution(p1,p2)
        else->error("Unknown distribution")
    }
    return when(op){"Density / PMF"->d.density(x);"Cumulative probability"->d.cumulativeProbability(x);else->{require(x>0&&x<1){"Enter probability between 0 and 1"};d.inverseCumulativeProbability(x)}}
}
fun integerFactors(raw:String):String{
    var n=BigInteger(raw.trim())
    require(n>BigInteger.ONE&&n.bitLength()<=40){"Enter a positive integer from 2 to 2⁴⁰−1"}
    val factors=mutableListOf<String>()
    var p=BigInteger.valueOf(2L)
    while(p*p<=n){
        var count=0
        while(n%p==BigInteger.ZERO){count++;n/=p}
        if(count>0)factors+=p.toString()+(if(count>1)"^$count" else "")
        p=if(p==BigInteger.valueOf(2L))BigInteger.valueOf(3)else p+BigInteger.valueOf(2L)
    }
    if(n>BigInteger.ONE)factors+=n.toString()
    return factors.joinToString(" × ")
}
fun dms(degrees:Double):String{
    require(degrees.isFinite()&&abs(degrees)<1e9)
    val a=abs(degrees);val d=floor(a).toLong();val m=floor((a-d)*60).toInt()
    return (if(degrees<0)"−"else"")+d+"° "+m+"′ "+formatNumber(((a-d)*60-m)*60)+"″"
}
fun baseOperation(rawA:String,rawB:String,radix:Int,op:String):String{
    val a=BigInteger(rawA.trim(),radix);val b=BigInteger(rawB.trim(),radix)
    val r=when(op){"AND"->a.and(b);"OR"->a.or(b);"XOR"->a.xor(b);"NOT A"->a.not();"Left shift"->a.shiftLeft(b.toInt().also{require(b.bitLength()<12&&it>=0)});"Right shift"->a.shiftRight(b.toInt().also{require(b.bitLength()<12&&it>=0)});else->error("Unknown operation")}
    return r.toString(radix).uppercase()
}
