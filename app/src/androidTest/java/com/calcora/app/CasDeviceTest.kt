package com.calcora.app

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.calcora.app.engine.Cas
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class CasDeviceTest {
    @Test fun symbolicAlgebraOnAndroid(){
        assertEquals("1/2",Cas.evaluate("1/3+1/6"))
        assertEquals("x^2",Cas.evaluate("Integrate(2*x,x)"))
        assertEquals("2*x",Cas.evaluate("D(x^2,x)"))
        assertEquals("-2",Cas.evaluate("Det({{1,2},{3,4}})"))
    }
}
