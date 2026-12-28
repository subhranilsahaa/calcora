package com.calcora.app.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.calcora.app.engine.*
import kotlin.math.*

@Composable
fun AlgebraTool(){
    val options=listOf("Expand polynomial","Factor polynomial","Polynomial roots","Simplify")
    var op by rememberSaveable{mutableStateOf(options.first())}
    var input by rememberSaveable{mutableStateOf("(x+2)*(x-3)")}
    Text("Algebra",style=MaterialTheme.typography.headlineMedium)
    Choice("Operation",options,op){op=it}
    Field(input,{input=it},"Expression in x")
    Compute{
        val e=parseEquation(input)
        when(op){
            "Simplify"->e.simplify().render()
            "Expand polynomial"->Polynomial.from(e).text()
            "Factor polynomial"->factorPolynomial(Polynomial.from(e))
            else->Polynomial.from(e).roots().joinToString("\n"){ "x = ${it.format()}" }
        }
    }
}
@Composable
fun RegressionTool(){
    var a by rememberSaveable{mutableStateOf("1,2,3,4,5")}
    var b by rememberSaveable{mutableStateOf("2,3,5,7,8")}
    Text("Linear regression",style=MaterialTheme.typography.headlineMedium)
    Field(a,{a=it},"X values",lines=3)
    Field(b,{b=it},"Y values",lines=3)
    Compute("Fit line"){regression(vector(a),vector(b))}
}
@Composable
fun DistributionTool(){
    val kinds=listOf("Normal","Binomial","Poisson","Student t","Chi-square","F","Exponential","Uniform")
    val operations=listOf("Density / PMF","Cumulative probability","Inverse cumulative")
    var kind by rememberSaveable{mutableStateOf(kinds.first())}
    var op by rememberSaveable{mutableStateOf(operations[1])}
    var a by rememberSaveable{mutableStateOf("0")}
    var b by rememberSaveable{mutableStateOf("1")}
    var x by rememberSaveable{mutableStateOf("1")}
    Text("Probability distributions",style=MaterialTheme.typography.headlineMedium)
    Choice("Distribution",kinds,kind){
        kind=it;a=when(it){"Normal"->"0";"Binomial"->"10";"Uniform"->"0";else->"5"}
        b=if(it=="Binomial")"0.5" else "1"
    }
    Choice("Operation",operations,op){op=it;x=if(it=="Inverse cumulative")"0.95" else "1"}
    val label=when(kind){"Normal"->"Mean μ";"Binomial"->"Trials n";"Uniform"->"Lower a";"F"->"Numerator degrees of freedom";"Poisson","Exponential"->"Mean";else->"Degrees of freedom"}
    Field(a,{a=it},label)
    if(kind in listOf("Normal","Binomial","F","Uniform"))Field(b,{b=it},when(kind){"Normal"->"Standard deviation σ";"Binomial"->"Probability p";"Uniform"->"Upper b";else->"Denominator degrees of freedom"})
    Field(x,{x=it},if(op=="Inverse cumulative")"Probability" else "x")
    Compute{
        fun real(s:String)=Parser(s).parse().eval().real()
        formatNumber(distribution(kind,op,real(a),real(b),real(x)))
    }
}
@Composable
fun NumberTool(){
    var op by rememberSaveable{mutableStateOf("Prime factorization")}
    var a by rememberSaveable{mutableStateOf("360")}
    var b by rememberSaveable{mutableStateOf("30")}
    Text("Number operations",style=MaterialTheme.typography.headlineMedium)
    Choice("Operation",listOf("Prime factorization","Degrees to DMS","DMS to decimal","GCD","LCM","Polar form"),op){op=it;a=if(it=="DMS to decimal")"12,30,0" else "360"}
    Field(a,{a=it},if(op=="DMS to decimal")"Degrees, minutes, seconds" else "Value")
    if(op in listOf("GCD","LCM"))Field(b,{b=it},"Second integer")
    Compute{
        when(op){
            "Prime factorization"->integerFactors(a)
            "Degrees to DMS"->dms(Parser(a).parse().eval().real())
            "DMS to decimal"->{val v=vector(a);require(v.size==3&&v[1] in 0.0..<60.0&&v[2] in 0.0..<60.0){"Enter degrees, minutes and seconds"};formatNumber((abs(v[0])+v[1]/60+v[2]/3600)*(if(v[0]<0)-1 else 1))}
            "Polar form"->{val z=Parser(a).parse().eval();"r = ${formatNumber(z.abs())}\nθ = ${formatNumber(z.arg())} rad\nθ = ${formatNumber(z.arg()*180/PI)}°"}
            else->Parser(op.lowercase()+"($a,$b)").parse().eval().format()
        }
    }
}
@Composable
fun NotebookTool(state:CalcState){
    var script by rememberSaveable{mutableStateOf("a=5\nf(x)=x^2+a\nf(3)")}
    var stored by remember{mutableStateOf("")}
    Text("Math notebook",style=MaterialTheme.typography.headlineMedium)
    Text("Use one statement per line or separate with semicolons. Variables and functions are shared with Calculate during this session.",style=MaterialTheme.typography.bodyMedium)
    Field(script,{script=it},"Statements",lines=6)
    Compute("Run"){state.session.run(script,state.angle)}
    Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){
        OutlinedButton(onClick={stored=state.session.contents()}){Text("Show definitions")}
        OutlinedButton(onClick={state.session.clear();stored=""}){Text("Clear variables")}
    }
    if(stored.isNotBlank())Text(stored)
}
private data class Formula(val category:String,val name:String,val equation:String,val explanation:String)
private val formulas=listOf(
    Formula("Mathematics","Quadratic equation","x = (−b ± √(b² − 4ac))/(2a)","For ax² + bx + c = 0, a ≠ 0."),
    Formula("Mathematics","Arithmetic progression","aₙ = a₁ + (n−1)d","Sum: Sₙ = n(a₁+aₙ)/2."),
    Formula("Mathematics","Geometric progression","aₙ = a₁rⁿ⁻¹","Sₙ = a₁(1−rⁿ)/(1−r), r ≠ 1."),
    Formula("Mathematics","Circle","A = πr²; C = 2πr","Area and circumference."),
    Formula("Mathematics","Triangle","A = ½bh","Heron's rule: √(s(s−a)(s−b)(s−c)), s=(a+b+c)/2."),
    Formula("Mathematics","Sphere","V = 4πr³/3; A = 4πr²","Volume and surface area."),
    Formula("Mathematics","Cylinder","V = πr²h; A = 2πr(r+h)","Includes the two circular ends."),
    Formula("Mathematics","Pythagorean theorem","a² + b² = c²","For a right triangle, c is the hypotenuse."),
    Formula("Mathematics","Product rule","(uv)′ = u′v + uv′","Differentiation."),
    Formula("Mathematics","Integration by parts","∫u dv = uv − ∫v du","Integration."),
    Formula("Mathematics","Binomial coefficients","C(n,r) = n! / (r!(n−r)!)","0 ≤ r ≤ n."),
    Formula("Mathematics","Euler's formula","eⁱᶿ = cos θ + i sin θ","Complex exponential."),
    Formula("Physics","Motion with constant acceleration","v = u + at; s = ut + ½at²","Also v² = u² + 2as."),
    Formula("Physics","Newton's second law","F = ma","Net force on a constant-mass object."),
    Formula("Physics","Kinetic energy","E = ½mv²","Classical, nonrelativistic motion."),
    Formula("Physics","Momentum","p = mv","Impulse equals change in momentum."),
    Formula("Physics","Gravitation","F = Gm₁m₂/r²","Magnitude for point masses."),
    Formula("Physics","Wave speed","v = fλ","Frequency times wavelength."),
    Formula("Physics","Ohm's law","V = IR","For an ohmic conductor."),
    Formula("Physics","DC electrical power","P = VI = I²R = V²/R","Resistive load."),
    Formula("Physics","Capacitor energy","U = ½CV²","Energy stored in an ideal capacitor."),
    Formula("Physics","AC RMS","Vᵣₘₛ = Vₚ/√2","Only for a sinusoidal waveform."),
    Formula("Physics","Thin lens","1/f = 1/dₒ + 1/dᵢ","Use a consistent sign convention."),
    Formula("Physics","Photon energy","E = hf = hc/λ","In vacuum."),
    Formula("Chemistry","Amount of substance","n = m/M","Mass divided by molar mass."),
    Formula("Chemistry","Ideal gas law","PV = nRT","Use absolute temperature."),
    Formula("Chemistry","Molar concentration","c = n/V","Volume in litres for mol/L."),
    Formula("Chemistry","Dilution","c₁V₁ = c₂V₂","Solute quantity conserved."),
    Formula("Chemistry","Gibbs energy","ΔG = ΔH − TΔS","At a specified temperature."),
    Formula("Chemistry","pH","pH = −log₁₀(aH⁺)","Uses hydrogen ion activity."),
    Formula("Chemistry","Rate law","r = k[A]ᵐ[B]ⁿ","Orders are found experimentally."),
    Formula("Chemistry","Arrhenius equation","k = Ae^(−Eₐ/RT)","Temperature dependence of reaction rate.")
)
@Composable
fun FormulaTool(){
    var category by rememberSaveable{mutableStateOf("All")}
    var query by rememberSaveable{mutableStateOf("")}
    val context=LocalContext.current
    Text("Formula reference",style=MaterialTheme.typography.headlineMedium)
    Choice("Subject",listOf("All","Mathematics","Physics","Chemistry"),category){category=it}
    Field(query,{query=it},"Search formulas")
    formulas.filter{(category=="All"||it.category==category)&&(query.isBlank()||listOf(it.name,it.equation,it.explanation).any{v->v.contains(query,true)})}.forEach{f->
        ElevatedCard(onClick={copy(context,f.equation)},modifier=Modifier.fillMaxWidth()){
            Column(Modifier.padding(16.dp),verticalArrangement=Arrangement.spacedBy(4.dp)){
                Text(f.name,style=MaterialTheme.typography.titleMedium)
                Text(f.equation,style=MaterialTheme.typography.titleLarge,color=MaterialTheme.colorScheme.primary)
                Text(f.explanation,style=MaterialTheme.typography.bodyMedium)
            }
        }
    }
}
@Composable
fun ChemistryTool(){
    var mode by rememberSaveable{mutableStateOf("Balance equation")}
    var value by rememberSaveable{mutableStateOf("Fe + O2 = Fe2O3")}
    Text("Chemistry",style=MaterialTheme.typography.headlineMedium)
    Choice("Tool",listOf("Balance equation","Molar mass","Periodic table"),mode){
        mode=it;value=when(it){"Molar mass"->"Ca(OH)2";"Periodic table"->"";else->"Fe + O2 = Fe2O3"}
    }
    if(mode=="Periodic table"){
        Field(value,{value=it},"Search atomic number or symbol")
        Text("Approximate atomic masses (u); radioactive elements use representative mass numbers.",style=MaterialTheme.typography.bodySmall)
        elements.filter{value.isBlank()||it.symbol.contains(value,true)||it.number.toString()==value}.forEach{
            Row(Modifier.fillMaxWidth().padding(vertical=6.dp)){
                Text("${it.number}",Modifier.width(42.dp));Text(it.symbol,Modifier.weight(1f));Text(formatNumber(it.mass)+" u")
            }
            HorizontalDivider()
        }
    }else{
        Field(value,{value=it},if(mode=="Molar mass")"Chemical formula" else "Unbalanced equation")
        Compute{if(mode=="Molar mass")formatNumber(molarMass(value))+" g/mol" else balanceEquation(value)}
    }
}
