package com.aeropad.console.domain

import kotlinx.serialization.Serializable
import java.math.BigDecimal
import java.math.MathContext
import java.math.RoundingMode

@Serializable data class Calculation(val formula:String,val value:String)

/** A bounded, decimal (not floating-point) calculation tape. Operators are
 * data, not executable expressions. Multiplication and division take priority. */
@Serializable
data class DeskCalculator(
    val parts:List<String> = emptyList(), val entry:String="", val finished:Boolean=false,
    val formula:String="", val message:String="", val tape:List<Calculation> = emptyList()
) {
    companion object {
        val ops=setOf("+","−","×","÷")
        const val TAPE_LIMIT=8
        private val precision=MathContext(24,RoundingMode.HALF_EVEN)
        private fun print(n:BigDecimal):String {
            val v=n.stripTrailingZeros()
            if(v.signum()==0)return "0"
            require(v.precision()-v.scale() in -72..72){"Result exceeds the display range."}
            return v.toPlainString()
        }
        private fun evaluate(tokens:List<String>):String {
            require(tokens.isNotEmpty() && tokens.size%2==1 && tokens.size<=65){"Expression is incomplete."}
            var subtotal=tokens.first().toBigDecimal();var sum=BigDecimal.ZERO;var negative=false
            for(i in 1 until tokens.size step 2){
                val n=tokens[i+1].toBigDecimal()
                when(tokens[i]){
                    "×"->subtotal=subtotal.multiply(n,precision)
                    "÷"->{require(n.signum()!=0){"Cannot divide by zero."};subtotal=subtotal.divide(n,precision)}
                    "+","−"->{sum=if(negative)sum.subtract(subtotal,precision) else sum.add(subtotal,precision);negative=tokens[i]=="−";subtotal=n}
                    else->error("Unknown operator")
                }
            }
            return print(if(negative)sum.subtract(subtotal,precision) else sum.add(subtotal,precision))
        }
    }
    val display:String get()=entry.ifEmpty{parts.dropLast(1).lastOrNull() ?: "0"}
    val expression:String get()=if(finished)formula else (parts+entry).joinToString(" ").trim()
    fun recall(c:Calculation)=DeskCalculator(entry=c.value,finished=true,formula=c.formula,tape=tape)
    fun key(k:String):DeskCalculator {
        if(k=="AC")return DeskCalculator(tape=tape)
        val fresh=copy(message="")
        if(k.length==1 && k[0] in '0'..'9' || k=="."){
            val s=if(finished)DeskCalculator(tape=tape) else fresh
            val text=s.entry
            if(k=="." && '.' in text)return s
            if(text.count(Char::isDigit)>=18 && k!=".")return s.copy(message="Up to 18 digits per number.")
            val next=when{ k=="." && text.isEmpty()->"0.";k!="." && text=="0"->k;k!="." && text=="-0"->"-$k";else->text+k }
            return s.copy(entry=next)
        }
        if(k in ops){
            if(parts.size>=64 && entry.isNotEmpty())return fresh.copy(message="Press = before continuing.")
            val next=if(entry.isEmpty() && parts.isNotEmpty())parts.dropLast(1)+k else parts+display+k
            return fresh.copy(parts=next,entry="",finished=false,formula="")
        }
        return when(k){
            "⌫"->if(entry.isEmpty() && parts.size>=2)fresh.copy(parts=parts.dropLast(2),entry=parts[parts.size-2],finished=false,formula="") else fresh.copy(entry=entry.dropLast(1).removeSuffix("-"),finished=false,formula="")
            "±"->{val n=entry.ifEmpty{"0"};fresh.copy(entry=if(n.startsWith('-'))n.drop(1) else "-$n",finished=false,formula="")}
            "%"->try{fresh.copy(entry=print(entry.ifEmpty{"0"}.toBigDecimal().movePointLeft(2)),finished=false,formula="")}catch(_:Exception){fresh.copy(message="Result exceeds the display range.")}
            "="->{
                if(finished)return fresh
                if(parts.isNotEmpty() && entry.isEmpty())return fresh.copy(message="Enter the next number.")
                try {
                    val tokens=parts+entry.ifEmpty{"0"};val answer=evaluate(tokens);val line=Calculation(tokens.joinToString(" "),answer)
                    DeskCalculator(entry=answer,finished=true,formula=line.formula,tape=(listOf(line)+tape.filterNot{it==line}).take(TAPE_LIMIT))
                }catch(e:Exception){fresh.copy(message=e.message ?: "Check this calculation.")}
            }
            else->fresh
        }
    }
}
