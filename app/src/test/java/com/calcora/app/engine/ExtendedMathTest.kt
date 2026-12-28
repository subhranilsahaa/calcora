package com.calcora.app.engine

import org.junit.Assert.*
import org.junit.Test

class ExtendedMathTest {
    @Test fun polynomialExpansionAndRoots(){
        val p=Polynomial.from(Parser("(x+2)*(x-3)").parse())
        assertEquals(-6.0,p.c[0],1e-9)
        assertEquals(-1.0,p.c[1],1e-9)
        assertEquals(1.0,p.c[2],1e-9)
        val roots=p.roots().map{it.re}.sorted()
        assertEquals(-2.0,roots[0],1e-8)
        assertEquals(3.0,roots[1],1e-8)
        assertTrue(factorPolynomial(p).contains("x"))
    }
    @Test fun probabilities(){
        assertEquals(.5,distribution("Normal","Cumulative probability",0.0,1.0,0.0),1e-10)
        assertEquals(.375,distribution("Binomial","Density / PMF",4.0,.5,2.0),1e-10)
        assertEquals(1.0/Math.E,distribution("Poisson","Density / PMF",1.0,0.0,0.0),1e-10)
    }
    @Test fun definitions(){
        val session=MathSession()
        assertTrue(session.run("a=5\nf(x)=x^2+a\nf(3)",Angle.RAD).endsWith("14"))
        assertEquals(21.0,session.evaluate("f(4)",Angle.RAD).first.re,1e-10)
    }
    @Test fun chemicalBalance(){
        assertEquals(118,elements.size)
        assertEquals(18.015,molarMass("H2O"),1e-8)
        assertEquals(2,chemicalFormula("Ca(OH)2")["O"])
        assertEquals("4 Fe + 3 O2 → 2 Fe2O3",balanceEquation("Fe + O2 = Fe2O3"))
        assertEquals("2 H2 + O2 → 2 H2O",balanceEquation("H2 + O2 = H2O"))
    }
    @Test fun integerOperations(){
        assertEquals("2^3 × 3^2 × 5",integerFactors("360"))
        assertEquals("2",baseOperation("a","3",16,"AND"))
        assertEquals(6.0,Parser("gcd(48,18)").parse().eval().re,1e-10)
    }
    @Test fun matrixDecomposition(){
        val a=parseMatrix("2,0;0,3")
        assertTrue(a.eigensystem().contains("λ"))
        assertTrue(a.svdSummary().contains("Rank: 2"))
    }
}
