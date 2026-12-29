package com.calcora.app.engine

import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import kotlin.math.*

class GraphMathTest{
    @Test fun anchorZoomAndPan(){
        val v=Viewport(2.0,-3.0,10.0)
        val next=v.transform(400.0,300.0,100.0,60.0,18.0,-10.0,2.0)
        val beforeX=v.x+(100-200)*2*v.halfWidth/400
        val beforeY=v.y-(60-150)*2*v.halfWidth/400
        assertEquals(beforeX,next.x+(118-200)*2*next.halfWidth/400,1e-10)
        assertEquals(beforeY,next.y-(50-150)*2*next.halfWidth/400,1e-10)
    }
    @Test fun primitiveFunctionsAnglesParameters(){
        val doc=GraphDocument.defaults(GraphKind.CARTESIAN).copy(a=2.0)
        assertEquals(2.0,cartesianFunction("a*sin(x)",doc).at(PI/2,0.0,0.0),1e-12)
        assertEquals(2.0,cartesianFunction("a*sin(x)",doc.copy(angle=Angle.DEG)).at(90.0,0.0,0.0),1e-12)
        assertEquals(9.0,cartesianFunction("y=x^2",doc).at(3.0,0.0,0.0),1e-12)
    }
    @Test fun plotsAndAsymptotes()=runBlocking{
        val doc=GraphDocument(GraphKind.CARTESIAN,listOf(GraphCurve("1/x"),GraphCurve("sqrt(x)"),GraphCurve("bad(x)")))
        val g=sampleGraph(doc,Viewport().bounds(1.0),720,720)
        assertTrue(g.hasData);assertTrue(g.curves[0].line.any{it.isNaN()});assertTrue(g.curves[1].hasData);assertNotNull(g.curves[2].error)
        val trace=nearestGraphPoint(g,Viewport(),720.0,720.0,480.0,360.0,0)
        assertEquals(2.0,trace!!.x,1e-10);assertEquals(.5,trace.y,1e-10)
    }
    @Test fun implicitPointsAndParametric()=runBlocking{
        val viewport=Viewport().bounds(1.0)
        val implicit=sampleGraph(GraphDocument.defaults(GraphKind.IMPLICIT),viewport,640,640)
        assertTrue(implicit.curves[0].segments.size>80);assertTrue(implicit.curves[1].polygons.isNotEmpty())
        val p=parseGraphPoints("(1,2); -3,4; pi,0")
        assertArrayEquals(doubleArrayOf(1.0,2.0,-3.0,4.0,PI,0.0),p,1e-12)
        val param=sampleGraph(GraphDocument.defaults(GraphKind.PARAMETRIC),viewport,640,640)
        assertEquals(1.0,param.curves[0].line[0],1e-12)
        assertEquals(0.0,param.curves[0].line[1],1e-12)
        val polar=sampleGraph(GraphDocument.defaults(GraphKind.POLAR),viewport,640,640)
        assertEquals(2.0,polar.curves[0].line[0],1e-12)
    }
    @Test fun surfaceDomainAndUndefined()=runBlocking{
        val g=sampleSurfaces(GraphDocument.defaults(GraphKind.SURFACE))
        assertTrue(g.hasData);assertTrue(g.meshes[0].faces.size>1000)
        assertEquals(-5.0,g.meshes[0].xs.first(),1e-12)
        val hole=sampleSurfaces(GraphDocument(GraphKind.SURFACE,listOf(GraphCurve("sqrt(1-x^2-y^2)"))))
        assertTrue(hole.hasData);assertTrue(hole.meshes[0].zs.any{it.isNaN()})
    }
    @Test fun mathAnalysis(){
        val roots=graphRoots({x->x*x-4},-5.0,5.0)
        assertEquals(2,roots.size);assertEquals(-2.0,roots[0],1e-7);assertEquals(2.0,roots[1],1e-7)
        assertTrue(graphRoots({x->1/(x-.12345)},-1.0,1.0).isEmpty())
        assertTrue(graphRoots({x->(x-.12345).pow(2)},-1.0,1.0).any{abs(it-.12345)<1e-6})
        assertEquals(6.0,graphSlope({x->x*x},3.0),1e-6)
        assertEquals(1.0/3,graphIntegral({x->x*x},0.0,1.0),1e-10)
        assertEquals(2.0,niceGraphTick(1.6),1e-12)
    }
}
