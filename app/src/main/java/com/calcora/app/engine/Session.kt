package com.calcora.app.engine

/** A bounded, offline math notebook. Statements are arithmetic, variables and function definitions only. */
class MathSession {
    private data class Definition(val parameters:List<String>,val body:Expr)
    private val values=linkedMapOf<String,Complex>()
    private val definitions=linkedMapOf<String,Definition>()
    @Synchronized
    fun evaluate(raw:String,angle:Angle,extra:Map<String,Complex> = emptyMap()):Pair<Complex,String?> {
        val e=Parser(raw,definitions.keys).parse()
        val expanded=expand(e,emptyMap(),0)
        val c=expanded.eval(values+extra,angle)
        return c to expanded.exact()?.toString()
    }
    @Synchronized
    fun run(script:String,angle:Angle):String{
        require(script.length<=12000){"Notebook is too long"}
        val statements=script.split(';','\n').map{it.trim()}.filter{it.isNotEmpty()}
        require(statements.size in 1..100){"Enter up to 100 statements"}
        val outputs=mutableListOf<String>()
        for(statement in statements){
            val assignment=statement.split("=",limit=2)
            if(assignment.size==2){
                val lhs=assignment[0].trim().lowercase()
                val function=Regex("([a-z][a-z0-9_]{0,19})\\(([^()]*)\\)").matchEntire(lhs)
                if(function!=null){
                    val name=function.groupValues[1]
                    val params=function.groupValues[2].split(",").map{it.trim()}.filter{it.isNotBlank()}
                    require(params.isNotEmpty()&&params.size<=8&&params.distinct().size==params.size&&params.all{it.matches(Regex("[a-z][a-z0-9_]{0,19}"))}){"Invalid function parameters"}
                    require(definitions.size<100||name in definitions){"Function limit reached"}
                    definitions[name]=Definition(params,Parser(assignment[1],definitions.keys+name).parse())
                    outputs+="$lhs defined"
                }else{
                    require(lhs.matches(Regex("[a-z][a-z0-9_]{0,19}"))&&lhs !in setOf("pi","e","i")){"Invalid variable name"}
                    require(values.size<100||lhs in values){"Variable limit reached"}
                    val value=evaluate(assignment[1],angle).first
                    values[lhs]=value;outputs+="$lhs = ${value.format()}"
                }
            }else{
                val(value,exact)=evaluate(statement,angle)
                values["ans"]=value
                outputs+=exact?:value.format()
            }
        }
        return outputs.joinToString("\n")
    }
    @Synchronized
    fun contents():String=buildString{
        values.forEach{(key,value)->append("$key = ${value.format()}\n")}
        definitions.forEach{(key,def)->append("$key(${def.parameters.joinToString(",")}) = ${def.body.render()}\n")}
    }.trim()
    @Synchronized fun clear(){values.clear();definitions.clear()}
    private fun expand(e:Expr,bind:Map<String,Expr>,depth:Int):Expr{
        require(depth<=80){"Function expansion limit reached"}
        return when(e){
            is Expr.Num->e
            is Expr.Symbol->bind[e.name]?:e
            is Expr.Unary->e.copy(child=expand(e.child,bind,depth+1))
            is Expr.Binary->e.copy(left=expand(e.left,bind,depth+1),right=expand(e.right,bind,depth+1))
            is Expr.Fn->{
                val args=e.args.map{expand(it,bind,depth+1)}
                val fn=definitions[e.name]
                if(fn==null)e.copy(args=args)
                else{
                    require(args.size==fn.parameters.size){"${e.name} needs ${fn.parameters.size} arguments"}
                    expand(fn.body,fn.parameters.zip(args).toMap(),depth+1)
                }
            }
        }
    }
}
