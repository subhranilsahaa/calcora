package com.calcora.app.engine

import org.junit.Assert.*
import org.junit.Test
import kotlin.math.PI

class EngineTest {
    private fun eval(s:String,angle:Angle=Angle.RAD)=Parser(s).parse().eval(angle=angle)
    @Test fun precedenceAndImplicitMultiplication(){
        assertEquals(14.0,eval("2+3*4").re,1e-10)
        assertEquals(-4.0,eval("-2^2").re,1e-10)
        assertEquals(512.0,eval("2^3^2").re,1e-10)
        assertEquals(14.0,eval("2(3+4)").re,1e-10)
    }
    @Test fun exactRationalArithmetic(){
        assertEquals("1/2",Parser("1/3+1/6").parse().exact().toString())
        assertEquals("3/2",Parser("0.5+1").parse().exact().toString())
    }
    @Test fun anglesAndComplex(){
        assertEquals(0.5,eval("sin(30)",Angle.DEG).re,1e-10)
        assertEquals(1.0,eval("sin(pi/2)").re,1e-10)
        val root=eval("sqrt(-4)")
        assertEquals(0.0,root.re,1e-10)
        assertEquals(2.0,root.im,1e-10)
        assertEquals(-1.0,eval("i^2").re,1e-10)
    }
    @Test fun calculus(){
        val e=Parser("x^3+sin(x)").parse()
        assertEquals(12+kotlin.math.cos(2.0),e.derivative().function()(2.0),1e-9)
        assertEquals(1.0/3,integrate(Parser("x^2").parse().function(),0.0,1.0),1e-9)
        assertEquals(2.0,root(parseEquation("x^2=4").function(),0.0,3.0),1e-10)
        assertEquals(1.0,numericalLimit(Parser("sin(x)/x").parse().function(),0.0),1e-5)
        assertEquals(4.0,Parser("x^2").parse().antiderivative().derivative().function()(2.0),1e-9)
    }
    @Test fun matrices(){
        val a=parseMatrix("1,2;3,4")
        assertEquals(-2.0,a.determinant(),1e-10)
        assertEquals(2,a.rank())
        val identity=a.multiply(a.inverse())
        assertEquals(1.0,identity[0][0],1e-10)
        assertEquals(0.0,identity[0][1],1e-10)
        assertEquals(1,parseMatrix("1,2;2,4").rank())
    }
    @Test fun statisticsAndUnits(){
        assertEquals(2.0,statistics(listOf(1.0,2.0,3.0)).getValue("Mean"),1e-10)
        val t=unitCategories.getValue("Temperature")
        assertEquals(0.0,convert(32.0,t[1],t[0]),1e-10)
        assertEquals(32.0,convert(0.0,t[0],t[1]),1e-10)
    }
    @Test(expected=IllegalArgumentException::class) fun divisionByZero(){
        eval("1/0")
    }
}
