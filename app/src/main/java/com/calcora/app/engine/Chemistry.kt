package com.calcora.app.engine

import java.math.BigInteger
import kotlin.math.abs

private val symbols="H He Li Be B C N O F Ne Na Mg Al Si P S Cl Ar K Ca Sc Ti V Cr Mn Fe Co Ni Cu Zn Ga Ge As Se Br Kr Rb Sr Y Zr Nb Mo Tc Ru Rh Pd Ag Cd In Sn Sb Te I Xe Cs Ba La Ce Pr Nd Pm Sm Eu Gd Tb Dy Ho Er Tm Yb Lu Hf Ta W Re Os Ir Pt Au Hg Tl Pb Bi Po At Rn Fr Ra Ac Th Pa U Np Pu Am Cm Bk Cf Es Fm Md No Lr Rf Db Sg Bh Hs Mt Ds Rg Cn Nh Fl Mc Lv Ts Og".split(" ")
private val weights="1.008 4.0026 6.94 9.0122 10.81 12.011 14.007 15.999 18.9984 20.1797 22.9898 24.305 26.9815 28.085 30.9738 32.06 35.45 39.948 39.0983 40.078 44.9559 47.867 50.9415 51.9961 54.938 55.845 58.9332 58.6934 63.546 65.38 69.723 72.630 74.9216 78.971 79.904 83.798 85.4678 87.62 88.9058 91.224 92.9064 95.95 98 101.07 102.9055 106.42 107.8682 112.414 114.818 118.710 121.760 127.60 126.9045 131.293 132.9055 137.327 138.9055 140.116 140.9077 144.242 145 150.36 151.964 157.25 158.9254 162.500 164.9303 167.259 168.9342 173.045 174.9668 178.49 180.9479 183.84 186.207 190.23 192.217 195.084 196.9666 200.592 204.38 207.2 208.9804 209 210 222 223 226 227 232.0377 231.0359 238.0289 237 244 243 247 247 251 252 257 258 259 266 267 268 269 270 277 278 281 282 285 286 289 290 293 294 294".split(" ").map{it.toDouble()}
data class Element(val number:Int,val symbol:String,val mass:Double)
val elements=symbols.mapIndexed{i,s->Element(i+1,s,weights[i])}
private val known=symbols.toSet()

fun chemicalFormula(raw:String):Map<String,Int>{
    val s=raw.trim().replace(" ","").replace(Regex("\\((aq|s|l|g)\\)$"),"")
    var i=0
    require(s.isNotEmpty()&&s.length<=200){"Enter a compound formula"}
    fun count():Int{
        val start=i
        while(i<s.length&&s[i].isDigit())i++
        return if(start==i)1 else s.substring(start,i).toInt().also{require(it in 1..10000){"Invalid subscript"}}
    }
    fun group(depth:Int):MutableMap<String,Int>{
        require(depth<=10){"Too many nested groups"}
        val out=linkedMapOf<String,Int>()
        while(i<s.length&&s[i]!=')'){
            if(s[i]=='('||s[i]=='['){
                val close=if(s[i]=='(')')' else ']';i++
                val nested=group(depth+1);require(i<s.length&&s[i]==close){"Unclosed group"};i++
                val k=count();nested.forEach{(e,n)->out[e]=Math.addExact(out.getOrDefault(e,0),Math.multiplyExact(n,k))}
            }else{
                if(s[i]==']')break
                require(s[i].isUpperCase()){"Invalid formula near position ${i+1}"}
                val start=i++;if(i<s.length&&s[i].isLowerCase())i++
                val e=s.substring(start,i);require(e in known){"Unknown element $e"}
                val n=count();out[e]=Math.addExact(out.getOrDefault(e,0),n)
            }
        }
        return out
    }
    val result=group(0)
    require(i==s.length&&result.isNotEmpty()){"Invalid compound"}
    return result
}
fun molarMass(formula:String):Double{
    val content=chemicalFormula(formula)
    return content.entries.sumOf{(key,n)->elements.first{it.symbol==key}.mass*n}
}
fun balanceEquation(input:String):String{
    val parts=input.replace("→","=").replace("->","=").split("=")
    require(parts.size==2){"Use reactants = products"}
    val left=parts[0].split("+").map{it.trim()};val right=parts[1].split("+").map{it.trim()}
    val compounds=left+right
    require(compounds.size in 2..12){"Use 2–12 compounds"}
    val parsed=compounds.map(::chemicalFormula)
    val atoms=parsed.flatMap{it.keys}.distinct();val c=compounds.size
    val zero=Rational.of(BigInteger.ZERO);val one=Rational.of(BigInteger.ONE)
    val m=atoms.map{e->MutableList(c){j->Rational.of(BigInteger.valueOf(((parsed[j][e]?:0)*(if(j<left.size)1 else -1)).toLong()))}}.toMutableList()
    val pivots=mutableListOf<Int>();var row=0
    for(j in 0 until c){
        if(row==m.size)break
        val index=(row until m.size).firstOrNull{m[it][j].n!=BigInteger.ZERO}?:continue
        val tmp=m[index];m[index]=m[row];m[row]=tmp
        val pivot=m[row][j];for(k in 0 until c)m[row][k]=m[row][k]/pivot
        for(i in m.indices)if(i!=row){val f=m[i][j];for(k in 0 until c)m[i][k]=m[i][k]-f*m[row][k]}
        pivots+=j;row++
    }
    val free=(0 until c).filter{it !in pivots}
    require(free.size==1){"Equation does not have a unique one-dimensional balance"}
    val x=MutableList(c){zero};x[free[0]]=one
    pivots.forEachIndexed{i,j->x[j]=-m[i][free[0]]}
    require(x.all{it.n.signum()>0}||x.all{it.n.signum()<0}){"No positive balance found"}
    val lcm=x.fold(BigInteger.ONE){a,b->a/a.gcd(b.d)*b.d}
    val integers=x.map{(it.n*(lcm/it.d)).abs()};val gcd=integers.reduce{a,b->a.gcd(b)}
    val terms=compounds.mapIndexed{i,s->val n=integers[i]/gcd;(if(n==BigInteger.ONE)"" else "$n ")+s}
    return terms.take(left.size).joinToString(" + ")+" → "+terms.drop(left.size).joinToString(" + ")
}
