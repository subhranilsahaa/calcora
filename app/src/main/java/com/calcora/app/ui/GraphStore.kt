package com.calcora.app.ui

import android.content.Context
import com.calcora.app.engine.*
import org.json.JSONArray
import org.json.JSONObject

internal data class GraphWorkspace(val name:String,val doc:GraphDocument,val view:Viewport=Viewport(),val camera:SurfaceCamera=SurfaceCamera(),val id:Long=System.currentTimeMillis())

/** Graphs and workspaces live only on the device. A corrupt record falls back to defaults. */
internal class GraphStore(context:Context){
    private val prefs=context.getSharedPreferences("calcora_graphs_v1",Context.MODE_PRIVATE)
    fun currentKind()=runCatching{GraphKind.valueOf(prefs.getString("kind","CARTESIAN")!!)}.getOrDefault(GraphKind.CARTESIAN)
    fun select(kind:GraphKind){prefs.edit().putString("kind",kind.name).apply()}
    fun current(kind:GraphKind):GraphWorkspace=runCatching{decode(JSONObject(prefs.getString("current_"+kind.name,"")!!))}.getOrElse{GraphWorkspace("",GraphDocument.defaults(kind),Viewport(halfWidth=if(kind==GraphKind.CARTESIAN)6.0 else 5.0))}
    fun saveCurrent(workspace:GraphWorkspace){prefs.edit().putString("current_"+workspace.doc.kind.name,encode(workspace).toString()).apply()}
    fun named():List<GraphWorkspace>{
        val array=runCatching{JSONArray(prefs.getString("saved","[]"))}.getOrElse{JSONArray()}
        return (0 until array.length()).mapNotNull{runCatching{decode(array.getJSONObject(it))}.getOrNull()}
    }
    fun save(workspace:GraphWorkspace){write((listOf(workspace)+named().filter{it.id!=workspace.id}).take(30))}
    fun delete(id:Long){write(named().filter{it.id!=id})}
    private fun write(list:List<GraphWorkspace>){prefs.edit().putString("saved",JSONArray(list.map(::encode)).toString()).apply()}
    private fun encode(w:GraphWorkspace):JSONObject{
        val d=w.doc
        return JSONObject().put("id",w.id).put("name",w.name).put("kind",d.kind.name).put("angle",d.angle.name)
            .put("curves",JSONArray(d.curves.map{JSONObject().put("expression",it.expression).put("visible",it.visible)}))
            .put("tMin",d.tMin).put("tMax",d.tMax).put("domain",d.domain).put("a",d.a).put("b",d.b).put("c",d.c)
            .put("grid",d.grid).put("axes",d.axes).put("connect",d.connectPoints).put("wireframe",d.wireframe).put("quality",d.quality)
            .put("x",w.view.x).put("y",w.view.y).put("halfWidth",w.view.halfWidth)
            .put("yaw",w.camera.yaw).put("tilt",w.camera.tilt).put("zoom",w.camera.zoom)
    }
    private fun decode(o:JSONObject):GraphWorkspace{
        val kind=GraphKind.valueOf(o.getString("kind"))
        val array=o.getJSONArray("curves")
        val curves=(0 until minOf(array.length(),if(kind==GraphKind.SURFACE)3 else 8)).map{val c=array.getJSONObject(it);GraphCurve(c.getString("expression").take(10000),c.optBoolean("visible",true))}
        fun num(key:String,fallback:Double)=o.optDouble(key,fallback).takeIf{it.isFinite()}?:fallback
        val d=GraphDocument(kind,curves,Angle.valueOf(o.optString("angle","RAD")),num("tMin",0.0),num("tMax",2*Math.PI),num("domain",5.0).coerceIn(1e-6,1e8),
            num("a",1.0),num("b",1.0),num("c",1.0),o.optBoolean("grid",true),o.optBoolean("axes",true),o.optBoolean("connect",false),o.optBoolean("wireframe",false),o.optInt("quality",1).coerceIn(0,2))
        return GraphWorkspace(o.optString("name",""),d,Viewport(num("x",0.0),num("y",0.0),num("halfWidth",6.0).coerceIn(1e-6,1e9)),SurfaceCamera(num("yaw",-.65),num("tilt",.65).coerceIn(-1.45,1.45),num("zoom",1.0).coerceIn(.35,5.0)),o.optLong("id",0))
    }
}
