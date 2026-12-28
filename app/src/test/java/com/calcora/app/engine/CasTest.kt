package com.calcora.app.engine
import org.junit.Assert.*
import org.junit.Test

class CasTest {
    @Test fun exactAndSymbolic(){
        assertEquals("1/2",Cas.evaluate("1/3+1/6"))
        assertEquals("x^2",Cas.evaluate("Integrate(2*x,x)"))
        assertEquals("2*x",Cas.evaluate("D(x^2,x)"))
        assertEquals("-2",Cas.evaluate("Det({{1,2},{3,4}})"))
    }
    @Test fun blocksNonMath(){
        assertTrue(runCatching{Cas.normalize("Import(1)")}.isFailure)
        assertTrue(runCatching{Cas.normalize("x=2")}.isFailure)
        assertTrue(runCatching{Cas.normalize("Run(123)")}.isFailure)
        assertTrue(runCatching{Cas.normalize("foo(x)")}.isFailure)
        assertEquals("Solve(x^2==4,x)",Cas.normalize("Solve(x^2==4,x)"))
    }
}
