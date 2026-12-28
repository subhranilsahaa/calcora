package com.calcora.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import com.calcora.app.engine.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.math.BigInteger
import kotlin.math.*

private data class ToolEntry(val key:String,val name:String,val detail:String,val icon:ImageVector)
private val toolGroups=linkedMapOf(
    "Mathematics" to listOf(
        ToolEntry("CAS","Symbolic math","Exact algebra & calculus",Icons.Rounded.Functions),
        ToolEntry("Calculus","Calculus","Derivatives & integrals",Icons.Rounded.Timeline),
        ToolEntry("Algebra","Algebra","Expand & simplify",Icons.Rounded.Calculate),
        ToolEntry("Equation","Equations","Find solutions",Icons.Rounded.Balance),
        ToolEntry("Matrix","Matrices","Linear algebra",Icons.Rounded.GridOn),
        ToolEntry("Vector","Vectors","Dot & cross products",Icons.Rounded.NorthEast),
        ToolEntry("Table","Function table","Evaluate a range",Icons.Rounded.TableChart),
        ToolEntry("Number","Number theory","Integers & factors",Icons.Rounded.Tag)
    ),
    "Data & probability" to listOf(
        ToolEntry("Statistics","Statistics","Summarize data",Icons.Rounded.BarChart),
        ToolEntry("Regression","Regression","Fit a model",Icons.Rounded.TrendingUp),
        ToolEntry("Distributions","Distributions","PDF, CDF & probability",Icons.Rounded.ShowChart)
    ),
    "Everyday & science" to listOf(
        ToolEntry("Units","Units","Convert measurements",Icons.Rounded.Straighten),
        ToolEntry("Base-N","Base-N","Binary & hexadecimal",Icons.Rounded.Memory),
        ToolEntry("Chemistry","Chemistry","Molar mass & equations",Icons.Rounded.Science),
        ToolEntry("Constants","Constants","Physical quantities",Icons.Rounded.Speed),
        ToolEntry("Formulas","Formulas","Quick reference",Icons.Rounded.MenuBook),
        ToolEntry("Notebook","Notebook","Variables & functions",Icons.Rounded.EditNote),
        ToolEntry("Scan","Scan","Read math from an image",Icons.Rounded.DocumentScanner)
    )
)
@Composable
fun ToolsScreen(angle:Angle,state:CalcState,onUseExpression:(String)->Unit){
    var mode by rememberSaveable{mutableStateOf("")}
    var search by rememberSaveable{mutableStateOf("")}
    val holder=rememberSaveableStateHolder()
    BackHandler(mode.isNotEmpty()){mode=""}
    if(mode.isEmpty()){
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal=12.dp,vertical=5.dp),verticalArrangement=Arrangement.spacedBy(12.dp)){
            OutlinedTextField(search,{search=it},modifier=Modifier.fillMaxWidth(),singleLine=true,shape=RoundedCornerShape(18.dp),
                placeholder={Text("Find a tool")},leadingIcon={Icon(Icons.Rounded.Search,null)},trailingIcon=if(search.isNotBlank()){{IconButton(onClick={search=""}){Icon(Icons.Rounded.Close,"Clear search")}}}else null)
            var found=false
            toolGroups.forEach{(group,entries)->
                val filtered=entries.filter{search.isBlank()||(it.name+" "+it.detail+" "+group).contains(search.trim(),ignoreCase=true)}
                if(filtered.isNotEmpty()){
                    found=true
                    Text(group,style=MaterialTheme.typography.titleSmall,color=MaterialTheme.colorScheme.onSurfaceVariant,modifier=Modifier.padding(start=4.dp))
                    filtered.chunked(2).forEach{pair->
                        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(8.dp)){
                            pair.forEach{entry->
                                Surface(onClick={mode=entry.key},shape=RoundedCornerShape(20.dp),color=MaterialTheme.colorScheme.surfaceContainerLow,modifier=Modifier.weight(1f)){
                                    Column(Modifier.padding(13.dp),verticalArrangement=Arrangement.spacedBy(5.dp)){
                                        Box(Modifier.size(36.dp).background(MaterialTheme.colorScheme.secondaryContainer,CircleShape),contentAlignment=Alignment.Center){
                                            Icon(entry.icon,null,Modifier.size(20.dp),tint=MaterialTheme.colorScheme.onSecondaryContainer)
                                        }
                                        Text(entry.name,style=MaterialTheme.typography.titleSmall,fontWeight=FontWeight.SemiBold,maxLines=1,overflow=TextOverflow.Ellipsis)
                                        Text(entry.detail,style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant,maxLines=2,minLines=2)
                                    }
                                }
                            }
                            if(pair.size==1)Spacer(Modifier.weight(1f))
                        }
                    }
                }
            }
            if(!found)Text("No matching tools",color=MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }else{
        holder.SaveableStateProvider(mode){
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal=16.dp,vertical=4.dp),verticalArrangement=Arrangement.spacedBy(12.dp)){
                TextButton(onClick={mode=""},contentPadding=PaddingValues(0.dp)){
                    Icon(Icons.Rounded.ArrowBack,null,Modifier.size(18.dp));Spacer(Modifier.width(6.dp));Text("All tools")
                }
                when(mode){
                    "CAS"->CasTool()
                    "Calculus"->CalculusTool(angle)
                    "Equation"->EquationTool(angle)
                    "Matrix"->MatrixTool()
                    "Vector"->VectorTool()
                    "Statistics"->StatisticsTool()
                    "Units"->UnitTool()
                    "Base-N"->BaseTool()
                    "Table"->TableTool(angle)
                    "Algebra"->AlgebraTool()
                    "Regression"->RegressionTool()
                    "Distributions"->DistributionTool()
                    "Number"->NumberTool()
                    "Notebook"->NotebookTool(state)
                    "Formulas"->FormulaTool()
                    "Chemistry"->ChemistryTool()
                    "Scan"->ScanTool(onUseExpression)
                    "Constants"->ConstantsTool()
                }
            }
        }
    }
}

@Composable
private fun CasTool(){
    var expression by rememberSaveable{mutableStateOf("Integrate(x*sin(x),x)")}
    var precision by rememberSaveable{mutableStateOf("Exact")}
    var category by rememberSaveable{mutableStateOf("Calculus")}
    var function by rememberSaveable{mutableStateOf("Integrate")}
    val templates=mapOf(
        "Integrate" to "Integrate(x*sin(x),x)","D" to "D(x^3+sin(x),x)","Limit" to "Limit(sin(x)/x,x->0)",
        "Solve" to "Solve(x^3-2*x==0,x)","Factor" to "Factor(x^4-1)","Expand" to "Expand((x+1)^5)",
        "Det" to "Det({{1,2},{3,4}})","Inverse" to "Inverse({{1,2},{3,4}})","Eigenvalues" to "Eigenvalues({{1,2},{3,4}})",
        "N" to "N(Pi,50)","Sum" to "Sum(1/k^2,{k,1,Infinity})","Series" to "Series(sin(x),{x,0,7})",
        "Mean" to "Mean({1,2,3,4})","Simplify" to "Simplify(sin(x)^2+cos(x)^2)"
    )
    Text("Symbolic math",style=MaterialTheme.typography.headlineMedium)
    Field(expression,{expression=it},"Math expression",support="Use == for equations, { } for lists, and parentheses for functions. Trigonometry uses radians.",lines=3)
    Choice("Precision",listOf("Exact","15 digits","30 digits","50 digits","100 digits"),precision){precision=it}
    Compute("Evaluate"){Cas.evaluate(expression,precision.substringBefore(" ").toIntOrNull())}
    HorizontalDivider()
    Text("Function library",style=MaterialTheme.typography.titleMedium)
    Choice("Category",Cas.functionGroups.keys.toList(),category){category=it;function=Cas.functionGroups.getValue(it).first()}
    Choice("Function",Cas.functionGroups.getValue(category),function){function=it}
    FilledTonalButton(onClick={expression=templates[function]?:"$function("},modifier=Modifier.fillMaxWidth()){Text("Insert function")}
}
@Composable
internal fun Choice(label:String,options:List<String>,selected:String,onChange:(String)->Unit){
    var expanded by remember{mutableStateOf(false)}
    Column {
        Text(label,style=MaterialTheme.typography.labelMedium)
        Box{
            OutlinedButton(onClick={expanded=true},modifier=Modifier.fillMaxWidth()){Text("$selected  ▾")}
            DropdownMenu(expanded=expanded,onDismissRequest={expanded=false}){
                options.forEach{opt->DropdownMenuItem(text={Text(opt)},onClick={onChange(opt);expanded=false})}
            }
        }
    }
}
@Composable
internal fun Field(value:String,onChange:(String)->Unit,label:String,modifier:Modifier=Modifier.fillMaxWidth(),support:String="",lines:Int=1){
    OutlinedTextField(value,{onChange(it.take(12000))},label={Text(label)},modifier=modifier,
        supportingText=if(support.isBlank())null else {{Text(support)}},minLines=lines,maxLines=maxOf(lines,1))
}
@Composable
internal fun Compute(label:String="Calculate",calc:()->String){
    var result by remember{mutableStateOf("")};var error by remember{mutableStateOf(false)};var busy by remember{mutableStateOf(false)}
    val scope=rememberCoroutineScope();val context=LocalContext.current
    Button(onClick={
        busy=true;error=false;val action=calc
        scope.launch{
            try{result=withContext(Dispatchers.Default){action()};error=false}
            catch(e:Exception){if(e is kotlinx.coroutines.CancellationException)throw e;result=e.message?:"Calculation failed";error=true}
            finally{busy=false}
        }
    },enabled=!busy,modifier=Modifier.fillMaxWidth()){Text(if(busy)"Calculating…" else label)}
    if(result.isNotBlank()){
        Surface(color=if(error)MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.surfaceVariant,
            shape=RoundedCornerShape(20.dp),modifier=Modifier.fillMaxWidth()){
            Column(Modifier.padding(18.dp),verticalArrangement=Arrangement.spacedBy(8.dp)){
                Text(result,color=if(error)MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                    style=MaterialTheme.typography.bodyLarge,fontFamily=FontFamily.Monospace)
                if(!error)TextButton(onClick={copy(context,result)}){Text("Copy")}
            }
        }
    }
}
@Composable
private fun CalculusTool(angle:Angle){
    val ops=listOf("Symbolic derivative","Symbolic integral","Derivative at x","Definite integral","Limit","Simplify")
    var operation by rememberSaveable{mutableStateOf(ops.first())}
    var expression by rememberSaveable{mutableStateOf("x^3+sin(x)")}
    var a by rememberSaveable{mutableStateOf("0")}
    var b by rememberSaveable{mutableStateOf("1")}
    Text("Calculus",style=MaterialTheme.typography.headlineMedium)
    Choice("Operation",ops,operation){operation=it}
    Field(expression,{expression=it},"f(x)")
    if(operation in listOf("Derivative at x","Definite integral","Limit"))Field(a,{a=it},if(operation=="Definite integral")"Lower bound" else "x")
    if(operation=="Definite integral")Field(b,{b=it},"Upper bound")
    if(operation.startsWith("Symbolic"))Text("Symbolic calculus uses radians.",style=MaterialTheme.typography.bodySmall)
    Compute{
        val e=Parser(expression).parse()
        fun real(input:String)=Parser(input).parse().eval().real()
        when(operation){
            "Symbolic derivative"->Cas.evaluate("D($expression,x)")
            "Symbolic integral"->Cas.evaluate("Integrate($expression,x)")+" + C"
            "Limit"->"≈ "+formatNumber(numericalLimit(e.function(angle),real(a)))
            "Derivative at x"->"≈ "+formatNumber(numericalDerivative(e.function(angle),real(a)))
            "Definite integral"->"≈ "+formatNumber(integrate(e.function(angle),real(a),real(b)))
            else->e.simplify().render()
        }
    }
}
@Composable
private fun EquationTool(angle:Angle){
    var expression by rememberSaveable{mutableStateOf("x^2-2=0")}
    var lo by rememberSaveable{mutableStateOf("0")}
    var hi by rememberSaveable{mutableStateOf("2")}
    var kind by rememberSaveable{mutableStateOf("Numerical root")}
    var aa by rememberSaveable{mutableStateOf("1")}
    var bb by rememberSaveable{mutableStateOf("0")}
    var cc by rememberSaveable{mutableStateOf("-2")}
    Text("Equations",style=MaterialTheme.typography.headlineMedium)
    Choice("Method",listOf("Numerical root","Quadratic"),kind){kind=it}
    if(kind=="Quadratic"){
        Text("ax² + bx + c = 0");Field(aa,{aa=it},"a");Field(bb,{bb=it},"b");Field(cc,{cc=it},"c")
    }else{
        Field(expression,{expression=it},"Equation in x")
        Field(lo,{lo=it},"Lower bound");Field(hi,{hi=it},"Upper bound",support="The interval must bracket a sign-changing root.")
    }
    Compute("Solve"){
        fun real(x:String)=Parser(x).parse().eval().real()
        if(kind=="Quadratic"){
            val a=real(aa);val b=real(bb);val c=real(cc)
            require(a!=0.0||b!=0.0){"Not a linear or quadratic equation"}
            if(a==0.0)"x = "+formatNumber(-c/b)
            else{
                val disc=Complex(b*b-4*a*c).sqrt()
                "x₁ = "+((Complex(-b)+disc)/Complex(2*a)).format()+"\nx₂ = "+((Complex(-b)-disc)/Complex(2*a)).format()
            }
        }else "x ≈ "+formatNumber(root(parseEquation(expression).function(angle),real(lo),real(hi)))
    }
}
@Composable
private fun MatrixTool(){
    val ops=listOf("Determinant","Inverse","Rank","RREF","Transpose","A + B","A − B","A × B","Solve AX = B","Eigenvalues & vectors","SVD")
    var operation by rememberSaveable{mutableStateOf(ops.first())}
    var a by rememberSaveable{mutableStateOf("1, 2\n3, 4")}
    var b by rememberSaveable{mutableStateOf("2, 0\n1, 2")}
    Text("Matrices",style=MaterialTheme.typography.headlineMedium)
    Choice("Operation",ops,operation){operation=it}
    Field(a,{a=it},"Matrix A",support="Separate columns by commas; rows by newlines.",lines=4)
    if(operation.startsWith("A ")||operation.startsWith("Solve"))Field(b,{b=it},"Matrix B",lines=4)
    Compute{
        val x=parseMatrix(a)
        when(operation){
            "Determinant"->formatNumber(x.determinant());"Inverse"->x.inverse().formatMatrix()
            "Rank"->x.rank().toString();"RREF"->x.rref().formatMatrix();"Transpose"->x.transpose().formatMatrix()
            "Solve AX = B"->x.inverse().multiply(parseMatrix(b)).formatMatrix()
            "Eigenvalues & vectors"->x.eigensystem()
            "SVD"->x.svdSummary()
            "A + B"->x.add(parseMatrix(b)).formatMatrix();"A − B"->x.add(parseMatrix(b),true).formatMatrix()
            else->x.multiply(parseMatrix(b)).formatMatrix()
        }
    }
}
@Composable
private fun VectorTool(){
    var op by rememberSaveable{mutableStateOf("Dot product")}
    var a by rememberSaveable{mutableStateOf("1, 2, 3")}
    var b by rememberSaveable{mutableStateOf("4, 5, 6")}
    Text("Vectors",style=MaterialTheme.typography.headlineMedium)
    Choice("Operation",listOf("Dot product","Cross product","Magnitude","Angle"),op){op=it}
    Field(a,{a=it},"Vector A")
    if(op!="Magnitude")Field(b,{b=it},"Vector B")
    Compute{
        val x=vector(a)
        when(op){
            "Magnitude"->formatNumber(sqrt(dot(x,x)))
            "Cross product"->cross(x,vector(b)).joinToString(", ",prefix="[",postfix="]"){formatNumber(it)}
            "Angle"->{val y=vector(b);val denom=sqrt(dot(x,x)*dot(y,y));require(denom>0){"Zero-length vector"};formatNumber(acos((dot(x,y)/denom).coerceIn(-1.0,1.0))*180/PI)+"°"}
            else->formatNumber(dot(x,vector(b)))
        }
    }
}
@Composable
private fun StatisticsTool(){
    var data by rememberSaveable{mutableStateOf("2, 4, 4, 7, 9")}
    Text("Statistics",style=MaterialTheme.typography.headlineMedium)
    Field(data,{data=it},"Data",support="Separate values with spaces, commas or newlines.",lines=4)
    Compute{statistics(vector(data)).entries.joinToString("\n"){(key,v)->"$key: ${formatNumber(v)}"}}
}
@Composable
private fun UnitTool(){
    var category by rememberSaveable{mutableStateOf("Length")}
    val units=unitCategories.getValue(category)
    var from by rememberSaveable{mutableStateOf(units[0].name)}
    var to by rememberSaveable{mutableStateOf(units[1].name)}
    var value by rememberSaveable{mutableStateOf("1")}
    Text("Unit converter",style=MaterialTheme.typography.headlineMedium)
    Choice("Category",unitCategories.keys.toList(),category){
        category=it;from=unitCategories.getValue(it)[0].name;to=unitCategories.getValue(it)[1].name
    }
    Field(value,{value=it},"Value")
    Choice("From",units.map{it.name},from){from=it}
    Choice("To",units.map{it.name},to){to=it}
    Compute("Convert"){
        val x=Parser(value).parse().eval().real()
        formatNumber(convert(x,units.first{it.name==from},units.first{it.name==to}))+" $to"
    }
}
@Composable
private fun BaseTool(){
    val bases=linkedMapOf("Binary" to 2,"Octal" to 8,"Decimal" to 10,"Hexadecimal" to 16)
    var source by rememberSaveable{mutableStateOf("Decimal")}
    var value by rememberSaveable{mutableStateOf("255")}
    var op by rememberSaveable{mutableStateOf("Convert")}
    var b by rememberSaveable{mutableStateOf("1")}
    Text("Base-N",style=MaterialTheme.typography.headlineMedium)
    Choice("Input base",bases.keys.toList(),source){source=it}
    Choice("Operation",listOf("Convert","AND","OR","XOR","NOT A","Left shift","Right shift"),op){op=it}
    Field(value,{value=it},"Integer A")
    if(op !in listOf("Convert","NOT A"))Field(b,{b=it},"Integer B")
    Compute(if(op=="Convert")"Convert" else "Calculate"){
        require(value.length<=1024){"Number is too long"}
        if(op!="Convert")baseOperation(value,b,bases.getValue(source),op) else {
        val number=BigInteger(value.trim(),bases.getValue(source))
        bases.entries.joinToString("\n"){(name,radix)->"$name: ${number.toString(radix).uppercase()}"}}
    }
}
@Composable
private fun ConstantsTool(){
    val constants=listOf(
        "Speed of light (c)" to "299792458 m/s",
        "Planck constant (h)" to "6.62607015 × 10⁻³⁴ J·s",
        "Elementary charge (e)" to "1.602176634 × 10⁻¹⁹ C",
        "Boltzmann constant (k)" to "1.380649 × 10⁻²³ J/K",
        "Avogadro constant (Nₐ)" to "6.02214076 × 10²³ mol⁻¹",
        "Gas constant (R)" to "8.314462618 J/(mol·K)",
        "Standard gravity (g₀)" to "9.80665 m/s²",
        "Gravitational constant (G)" to "6.67430 × 10⁻¹¹ m³/(kg·s²)"
    )
    val context=LocalContext.current
    Text("Scientific constants",style=MaterialTheme.typography.headlineMedium)
    constants.forEach{(name,value)->
        ElevatedCard(onClick={copy(context,value)},modifier=Modifier.fillMaxWidth()){
            Column(Modifier.padding(16.dp)){
                Text(name,style=MaterialTheme.typography.labelLarge)
                Text(value,style=MaterialTheme.typography.bodyLarge,color=MaterialTheme.colorScheme.primary)
            }
        }
    }
}

@Composable
private fun TableTool(angle:Angle){
    var expression by rememberSaveable{mutableStateOf("x^2")}
    var start by rememberSaveable{mutableStateOf("-3")}
    var end by rememberSaveable{mutableStateOf("3")}
    var step by rememberSaveable{mutableStateOf("1")}
    Text("Function table",style=MaterialTheme.typography.headlineMedium)
    Field(expression,{expression=it},"f(x)")
    Field(start,{start=it},"Start")
    Field(end,{end=it},"End")
    Field(step,{step=it},"Step")
    Compute("Generate table"){
        fun real(s:String)=Parser(s).parse().eval().real()
        val a=real(start);val b=real(end);val h=real(step)
        require(h>0&&b>=a&&((b-a)/h)<=200){"Enter positive step and at most 201 rows"}
        val fn=Parser(expression).parse().function(angle)
        val count=floor((b-a)/h+1e-9).toInt()+1
        "x    |    f(x)\n"+(0 until count).joinToString("\n"){i->
            val x=a+i*h
            formatNumber(x)+"    |    "+runCatching{formatNumber(fn(x))}.getOrDefault("undefined")
        }
    }
}
