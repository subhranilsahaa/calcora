package com.calcora.app.engine

import org.matheclipse.core.eval.EvalEngine
import org.matheclipse.core.eval.ExprEvaluator
import java.util.Locale

/**
 * Access to the independent, published Symja computer algebra library.
 * The expression surface is mathematical only: no file, Java, network,
 * package-loading, I/O, assignment, or code-execution commands.
 */
object Cas {
    private val groups = linkedMapOf(
        "Algebra" to "Simplify FullSimplify Expand ExpandAll Factor FactorTerms Together Apart Cancel Collect Numerator Denominator PolynomialQuotient PolynomialRemainder PolynomialGCD PolynomialLCM Coefficient CoefficientList Exponent Resultant Discriminant Solve NSolve Reduce Eliminate Roots FindRoot GroebnerBasis Rationalize",
        "Calculus" to "D Derivative Integrate NIntegrate Limit Series Normal Sum Product NSum NProduct Minimize Maximize NMinimize NMaximize",
        "Linear algebra" to "Det Inverse Transpose ConjugateTranspose MatrixRank RowReduce LinearSolve NullSpace Eigenvalues Eigenvectors Eigensystem SingularValueDecomposition QRDecomposition LUDecomposition CholeskyDecomposition DiagonalMatrix IdentityMatrix MatrixPower Tr Trace Dot Cross Norm Normalize Outer KroneckerProduct TensorProduct",
        "Numbers" to "N Abs Sign Re Im Conjugate Arg Floor Ceiling Round IntegerPart FractionalPart Mod Quotient GCD LCM FactorInteger PrimeQ Prime PrimePi NextPrime Divisors DivisorSum Fibonacci LucasL Binomial Multinomial Factorial Factorial2 Power Sqrt Surd CubeRoot",
        "Trigonometry" to "Sin Cos Tan Cot Sec Csc ArcSin ArcCos ArcTan ArcCot ArcSec ArcCsc Sinh Cosh Tanh Coth Sech Csch ArcSinh ArcCosh ArcTanh ArcCoth Exp Log Log2 Log10 TrigExpand TrigReduce TrigToExp ExpToTrig",
        "Statistics" to "Mean Median Variance StandardDeviation Standardize Covariance Correlation SpearmanRho Quantile Quartiles Min Max Total Accumulate Differences Sort MeanDeviation HarmonicMean GeometricMean LinearModelFit Fit PDF CDF InverseCDF NormalDistribution BinomialDistribution PoissonDistribution StudentTDistribution ChiSquareDistribution FRatioDistribution ExponentialDistribution UniformDistribution BetaDistribution GammaDistribution WeibullDistribution",
        "Special functions" to "Gamma LogGamma Beta Erf Erfc Erfi InverseErf Zeta HurwitzZeta PolyLog BesselJ BesselY BesselI BesselK AiryAi AiryBi LegendreP ChebyshevT ChebyshevU HermiteH LaguerreL Hypergeometric2F1 Hypergeometric1F1 EllipticK EllipticE LambertW ProductLog",
        "Lists and logic" to "Table Range Length Reverse Flatten Join Take Drop First Last Part Union Intersection Complement MemberQ Equal Unequal Less LessEqual Greater GreaterEqual And Or Not Xor Boole Piecewise If Which TrueQ EvenQ OddQ Element ComplexExpand Refine Assuming"
    )
    val functionGroups: Map<String,List<String>> = groups.mapValues { it.value.split(" ").filter(String::isNotBlank) }
    private val safeFunctions = functionGroups.values.flatten().associateBy{it.lowercase(Locale.ROOT)}
    private val constants = setOf("Pi","E","I","Infinity","ComplexInfinity","Indeterminate","True","False","Reals","Integers","Complexes","EulerGamma","Catalan","GoldenRatio").associateBy{it.lowercase(Locale.ROOT)}
    fun normalize(raw:String):String {
        val source=raw.trim().replace("×","*").replace("÷","/").replace("−","-").replace("π","Pi").replace("∞","Infinity").replace("²","^2").replace("³","^3").replace("√","Sqrt")
        require(source.length in 1..1800){"Enter 1–1800 characters"}
        require(source.matches(Regex("[A-Za-z0-9+*/^().,{}\\[\\]<>!=&| %\\-\\t\\n]+"))){"Only mathematical notation is accepted"}
        require(!Regex("(?<![<>=!])=(?!=)").containsMatchIn(source)){"Use == for equations; assignments belong in the notebook"}
        require(!Regex("[)\\]}]\\s*\\[").containsMatchIn(source)){"Use Part(list,index) for indexing"}
        var depth=0
        for(c in source){if(c in "({[")depth++;if(c in ")}]")depth--;require(depth in 0..45){"Unbalanced or deeply nested expression"}}
        require(depth==0){"Unbalanced brackets"}
        val identifier=Regex("[A-Za-z][A-Za-z0-9]*")
        return identifier.replace(source){m->
            val key=m.value.lowercase(Locale.ROOT)
            val after=source.substring(m.range.last+1).trimStart().firstOrNull()
            val fn=safeFunctions[key]
            val constant=constants[key]
            if(after=='('||after=='[') {
                require(fn!=null){"Unknown or unavailable math function: ${m.value}"}
                fn
            } else {
                // Disallow arbitrary built-in symbols as higher-order evaluators. Only named
                // math constants, whitelisted functions and ordinary lowercase variables.
                require(fn!=null||constant!=null||m.value.matches(Regex("[a-z][a-z0-9]{0,18}"))){"Unknown mathematical symbol: ${m.value}"}
                require(key !in setOf("system","java","get","put","import","export","run","evaluate","apply","map","function","slot","set","setdelayed","quit","exit","toexpression","compoundexpression")){"Unavailable symbol"}
                constant ?: fn ?: m.value
            }
        }.replace("[","(").replace("]",")")
    }
    @Synchronized
    fun evaluate(raw:String,decimalDigits:Int?=null):String {
        val expression=normalize(raw)
        require(decimalDigits==null||decimalDigits in 2..100){"Precision must be 2–100 digits"}
        val engine=EvalEngine(true)
        engine.setFileSystemEnabled(false)
        engine.setRecursionLimit(192)
        engine.setIterationLimit(8192)
        val evaluator=ExprEvaluator(engine,true,0.toShort())
        val command=if(decimalDigits==null)expression else "N(($expression),$decimalDigits)"
        val result=evaluator.eval("TimeConstrained(($command),12)").toString()
        require(result!="$"+"Aborted"&&result!="Null"){"Calculation timed out or could not be completed"}
        require(result.length<=20000){"Result is too large to display"}
        return result
    }
}
