package com.calcora.app.engine

import java.math.BigDecimal
import java.math.BigInteger
import java.util.Locale
import kotlin.math.*

enum class Angle { DEG, RAD }

data class Complex(val re: Double, val im: Double = 0.0) {
    operator fun plus(b: Complex) = Complex(re + b.re, im + b.im)
    operator fun minus(b: Complex) = Complex(re - b.re, im - b.im)
    operator fun unaryMinus() = Complex(-re, -im)
    operator fun times(b: Complex) = Complex(re*b.re-im*b.im, re*b.im+im*b.re)
    operator fun div(b: Complex): Complex {
        require(b.re != 0.0 || b.im != 0.0) { "Division by zero" }
        val d = b.re*b.re+b.im*b.im
        return Complex((re*b.re+im*b.im)/d,(im*b.re-re*b.im)/d)
    }
    fun abs() = hypot(re, im)
    fun arg() = if (im == 0.0 && re < 0.0) PI else atan2(im,re)
    fun log(): Complex {
        require(abs() > 0) { "Logarithm of zero" }
        return Complex(ln(abs()),arg())
    }
    fun exp() = Complex(kotlin.math.exp(re)*cos(im),kotlin.math.exp(re)*sin(im))
    fun pow(b: Complex): Complex {
        if (b.re == 0.0 && b.im == 0.0) return Complex(1.0)
        if (im == 0.0 && b.im == 0.0 && (re >= 0 || b.re % 1.0 == 0.0)) {
            return Complex(re.pow(b.re))
        }
        return (log()*b).exp()
    }
    fun sqrt() = pow(Complex(0.5))
    fun sin() = Complex(kotlin.math.sin(re)*cosh(im),kotlin.math.cos(re)*sinh(im))
    fun cos() = Complex(kotlin.math.cos(re)*cosh(im),-kotlin.math.sin(re)*sinh(im))
    fun real(): Double {
        require(abs(im) < 1e-10 && re.isFinite()) { "A finite real value is required" }
        return re
    }
    fun format(): String {
        require(re.isFinite() && im.isFinite()) { "Result is undefined or too large" }
        val a=if (abs(re)<1e-13 && abs(im)>1e-13) 0.0 else re
        val b=if (abs(im)<1e-13) 0.0 else im
        return if (b==0.0) formatNumber(a) else if (a==0.0) formatNumber(b)+"i"
            else formatNumber(a)+(if(b<0) " − " else " + ")+formatNumber(abs(b))+"i"
    }
}

fun formatNumber(x: Double): String {
    if (x == 0.0) return "0"
    if (!x.isFinite()) return "undefined"
    return if (abs(x) >= 1e12 || abs(x) < 1e-8)
        String.format(Locale.ROOT,"%.10g",x).replace("e+","e")
    else BigDecimal.valueOf(x).round(java.math.MathContext(12)).stripTrailingZeros().toPlainString()
}

data class Rational private constructor(val n: BigInteger, val d: BigInteger) {
    companion object {
        fun of(n: BigInteger, d: BigInteger=BigInteger.ONE): Rational {
            require(d.signum()!=0) { "Division by zero" }
            val g=n.gcd(d); val sign=if(d.signum()<0) BigInteger.valueOf(-1) else BigInteger.ONE
            return Rational(n/g*sign,d/g*sign)
        }
        fun decimal(s: String): Rational {
            val x=BigDecimal(s).stripTrailingZeros()
            require(abs(x.scale())<=1000) { "Exponent is too large for exact arithmetic" }
            return if (x.scale()>=0) of(x.unscaledValue(),BigInteger.TEN.pow(x.scale()))
            else of(x.unscaledValue()*BigInteger.TEN.pow(-x.scale()))
        }
    }
    operator fun plus(b: Rational)=of(n*b.d+b.n*d,d*b.d)
    operator fun minus(b: Rational)=of(n*b.d-b.n*d,d*b.d)
    operator fun times(b: Rational)=of(n*b.n,d*b.d)
    operator fun div(b: Rational)=of(n*b.d,d*b.n)
    operator fun unaryMinus()=of(-n,d)
    fun pow(p: Int): Rational {
        require(abs(p.toLong())<=1000) { "Power too large for exact arithmetic" }
        return if(p>=0) of(n.pow(p),d.pow(p)) else of(d.pow(-p),n.pow(-p))
    }
    override fun toString()=if(d==BigInteger.ONE) n.toString() else "$n/$d"
}

sealed class Expr {
    data class Num(val text:String):Expr()
    data class Symbol(val name:String):Expr()
    data class Unary(val op:Char,val child:Expr):Expr()
    data class Binary(val op:Char,val left:Expr,val right:Expr):Expr()
    data class Fn(val name:String,val args:List<Expr>):Expr()
    fun eval(vars:Map<String,Complex> = emptyMap(), angle:Angle=Angle.RAD):Complex = when(this) {
        is Num -> Complex(text.toDouble())
        is Symbol -> vars[name] ?: when(name.lowercase(Locale.ROOT)) {
            "pi" -> Complex(PI); "e" -> Complex(E); "i" -> Complex(0.0,1.0)
            else -> error("Unknown variable: $name")
        }
        is Unary -> when(op) {
            '-' -> -child.eval(vars,angle)
            '+' -> child.eval(vars,angle)
            '%' -> child.eval(vars,angle)/Complex(100.0)
            '!' -> Complex(factorial(child.eval(vars,angle).real()))
            else -> error("Unknown operator")
        }
        is Binary -> {
            val a=left.eval(vars,angle);val b=right.eval(vars,angle)
            when(op) {'+'->a+b;'-'->a-b;'*'->a*b;'/'->a/b;'^'->a.pow(b);else->error("Unknown operator")}
        }
        is Fn -> {
            val a=args.map { it.eval(vars,angle) }
            val z=a.firstOrNull() ?: error("$name needs an argument")
            val ratio=if(angle==Angle.DEG) PI/180 else 1.0
            val t=z*Complex(ratio)
            if(name in listOf("min","max","mod","ncr","npr","atan2","gcd","lcm")) require(a.size==2) { "$name requires two arguments" } else require(a.size==1) { "$name requires one argument" }
            when(name) {
                "sin" -> t.sin(); "cos" -> t.cos(); "tan" -> t.sin()/t.cos()
                "asin" -> Complex(asin(z.real())/ratio); "acos" -> Complex(acos(z.real())/ratio); "atan" -> Complex(atan(z.real())/ratio)
                "sinh" -> Complex(sinh(z.real())); "cosh" -> Complex(cosh(z.real())); "tanh" -> Complex(tanh(z.real()))
                "sqrt" -> z.sqrt(); "cbrt" -> Complex(Math.cbrt(z.real()))
                "abs" -> Complex(z.abs()); "ln" -> z.log(); "log","log10" -> z.log()/Complex(ln(10.0)); "exp" -> z.exp()
                "gamma"->Complex(org.apache.commons.math3.special.Gamma.gamma(z.real()));"erf"->Complex(org.apache.commons.math3.special.Erf.erf(z.real()));"erfc"->Complex(org.apache.commons.math3.special.Erf.erfc(z.real()));"sign"->Complex(sign(z.real()));
                "gcd","lcm"->{val x=z.real();val y=a[1].real();require(x%1==0.0&&y%1==0.0&&abs(x)<1e15&&abs(y)<1e15){"Integer arguments required"};val u=BigInteger.valueOf(x.toLong()).abs();val v=BigInteger.valueOf(y.toLong()).abs();val g=u.gcd(v);Complex(if(name=="gcd")g.toDouble() else if(g==BigInteger.ZERO)0.0 else (u/g*v).toDouble())}
                "floor"->Complex(floor(z.real()));"ceil"->Complex(ceil(z.real()));"round"->Complex(round(z.real()))
                "re" -> Complex(z.re); "im" -> Complex(z.im); "arg"->Complex(z.arg()/ratio); "conj"->Complex(z.re,-z.im)
                "min" -> Complex(min(z.real(),a[1].real())); "max"->Complex(max(z.real(),a[1].real()))
                "mod" -> Complex(z.real()%a[1].real());"atan2"->Complex(atan2(z.real(),a[1].real())/ratio)
                "ncr"->Complex(combination(z.real(),a[1].real(),true));"npr"->Complex(combination(z.real(),a[1].real(),false))
                else -> error("Unknown function: $name")
            }
        }
    }
    fun exact(): Rational? = try {
        when(this) {
            is Num -> Rational.decimal(text)
            is Symbol, is Fn -> null
            is Unary -> child.exact()?.let { when(op) {
                '-' -> -it; '+' -> it; '%'->it/Rational.decimal("100")
                '!' -> if(it.d==BigInteger.ONE && it.n.signum()>=0 && it.n<=BigInteger.valueOf(500)) {
                    Rational.of((1..it.n.toInt()).fold(BigInteger.ONE){a,b->a*BigInteger.valueOf(b.toLong())})
                } else null
                else->null } }
            is Binary -> {
                val a=left.exact();val b=right.exact()
                if(a==null||b==null) null else when(op) {
                    '+'->a+b;'-'->a-b;'*'->a*b;'/'->a/b
                    '^'->if(b.d==BigInteger.ONE && b.n.bitLength()<15) a.pow(b.n.toInt()) else null
                    else->null
                }
            }
        }
    } catch(_:ArithmeticException){null} catch(_:IllegalArgumentException){null}
    fun render():String=when(this) {
        is Num->text
        is Symbol->name
        is Unary->if(op=='!'||op=='%') "(${child.render()})$op" else "$op(${child.render()})"
        is Binary->"(${left.render()}$op${right.render()})"
        is Fn->"$name(${args.joinToString(","){it.render()}})"
    }
}
private fun factorial(x:Double):Double {
    require(x>=0&&x<=170&&x%1==0.0){"Factorial requires an integer from 0 to 170"}
    return (1..x.toInt()).fold(1.0){a,b->a*b}
}
private fun combination(x:Double,y:Double,choose:Boolean):Double{
    require(x%1==0.0&&y%1==0.0&&x in 0.0..10000.0&&y in 0.0..x){"Requires integers 0 ≤ r ≤ n ≤ 10000"}
    val n=x.toInt();val r=if(choose) min(y.toInt(),n-y.toInt()) else y.toInt()
    var out=1.0
    for(i in 1..r) out*= (n-i+1).toDouble()/(if(choose)i.toDouble() else 1.0)
    return out
}

/** Recursive descent with right-associative exponentiation and implicit multiplication. */
class Parser(raw:String, private val userFunctions:Set<String> = emptySet()) {
    private val src=raw.replace("×","*").replace("÷","/").replace("−","-").replace("π","pi")
        .replace("√","sqrt").replace("²","^2").replace("³","^3").replace(" ","").replace("\n","")
    private var p=0
    private val funcs=setOf("sin","cos","tan","asin","acos","atan","sinh","cosh","tanh","sqrt","cbrt","abs","ln","log","log10","exp","floor","ceil","round","re","im","arg","conj","min","max","mod","atan2","ncr","npr","gamma","erf","erfc","sign","gcd","lcm")
    private fun peek()=src.getOrNull(p)
    private fun take(c:Char):Boolean {if(peek()==c){p++;return true};return false}
    fun parse():Expr {require(src.isNotEmpty()){"Enter an expression"};require(src.length<=1200){"Expression is too long"}
        var nesting=0
        for(c in src){if(c=='(')nesting++;if(c==')')nesting--;require(nesting<=70){"Expression is nested too deeply"}}
        require(src.count{it=='^'}<=70&& !Regex("[+-]{71,}").containsMatchIn(src)){"Too many nested powers"}
        val e=sum();require(p==src.length){"Unexpected character at position ${p+1}"};return e }
    private fun sum():Expr {
        var a=product()
        while(true) a=when {take('+')->Expr.Binary('+',a,product());take('-')->Expr.Binary('-',a,product());else->return a}
    }
    private fun product():Expr {
        var a=unary()
        while(true) a=when {
            take('*')->Expr.Binary('*',a,unary());take('/')->Expr.Binary('/',a,unary())
            peek()?.let { it=='('||it.isLetter() } == true -> Expr.Binary('*',a,unary())
            else->return a
        }
    }
    private fun unary():Expr=when {take('+')->Expr.Unary('+',unary());take('-')->Expr.Unary('-',unary());else->power()}
    private fun power():Expr {val a=postfix();return if(take('^')) Expr.Binary('^',a,unary()) else a}
    private fun postfix():Expr {var a=atom();while(true) a=when{take('!')->Expr.Unary('!',a);take('%')->Expr.Unary('%',a);else->return a}}
    private fun atom():Expr {
        if(take('(')){val a=sum();require(take(')')){"Missing closing parenthesis"};return a}
        val c=peek()?:error("Incomplete expression")
        if(c.isDigit()||c=='.') {
            val start=p
            while(peek()?.let{it.isDigit()||it=='.'}==true)p++
            if(peek()=='e'||peek()=='E'){
                val old=p;p++
                if(peek()=='+'||peek()=='-')p++
                val digitStart=p
                while(peek()?.isDigit()==true)p++
                if(p==digitStart)p=old
            }
            val text=src.substring(start,p);require(text.toDoubleOrNull()!=null){"Invalid number"};return Expr.Num(text)
        }
        if(c.isLetter()||c=='_'){
            val start=p
            while(peek()?.let{it.isLetterOrDigit()||it=='_'}==true)p++
            val name=src.substring(start,p).lowercase(Locale.ROOT)
            if((name in funcs || name in userFunctions) && take('(')){
                val args=mutableListOf<Expr>()
                if(!take(')')) {do{args+=sum()}while(take(','));require(take(')')){"Missing closing parenthesis"} }
                return Expr.Fn(name,args)
            }
            return Expr.Symbol(name)
        }
        error("Unexpected '$c'")
    }
}
