package dev.fieldnote.engine.expr

/**
 * A node of a parsed expression. Every node remembers the [position] of its first
 * character so later checks can point at the exact place in the source.
 */
public sealed interface Expr {
    /** Zero-based offset of this node in the source text. */
    public val position: Int

    /** A number literal such as `18` or `2.5`. */
    public data class NumberLiteral(val value: Double, override val position: Int) : Expr

    /** A text literal such as `"yes"`. */
    public data class TextLiteral(val value: String, override val position: Int) : Expr

    /** `true` or `false`. */
    public data class BooleanLiteral(val value: Boolean, override val position: Int) : Expr

    /** The answer of the question named [name]. */
    public data class Reference(val name: String, override val position: Int) : Expr

    /** The answer of the question currently being validated, written `.`. */
    public data class SelfReference(override val position: Int) : Expr

    /** A list literal such as `["a", "b"]`. */
    public data class ListLiteral(val items: List<Expr>, override val position: Int) : Expr

    /** A prefix operator applied to [operand]. */
    public data class Unary(val operator: UnaryOperator, val operand: Expr, override val position: Int) : Expr

    /** An infix operator applied to [left] and [right]. */
    public data class Binary(
        val operator: BinaryOperator,
        val left: Expr,
        val right: Expr,
        override val position: Int,
    ) : Expr

    /** A call of one of the built-in [Functions]. */
    public data class Call(val name: String, val arguments: List<Expr>, override val position: Int) : Expr
}

/** Prefix operators. */
public enum class UnaryOperator(public val symbol: String) {
    Not("!"),
    Negate("-"),
}

/** Infix operators, from loosest to tightest binding group. */
public enum class BinaryOperator(public val symbol: String) {
    Or("||"),
    And("&&"),
    Equal("=="),
    NotEqual("!="),
    Less("<"),
    LessOrEqual("<="),
    Greater(">"),
    GreaterOrEqual(">="),
    In("in"),
    Plus("+"),
    Minus("-"),
    Times("*"),
    Divide("/"),
}

/** Returns the names of every question this expression reads, in order of appearance. */
public fun Expr.references(): Set<String> {
    val names = linkedSetOf<String>()
    fun visit(node: Expr) {
        when (node) {
            is Expr.Reference -> names += node.name
            is Expr.ListLiteral -> node.items.forEach(::visit)
            is Expr.Unary -> visit(node.operand)
            is Expr.Binary -> {
                visit(node.left)
                visit(node.right)
            }
            is Expr.Call -> node.arguments.forEach(::visit)
            is Expr.NumberLiteral, is Expr.TextLiteral, is Expr.BooleanLiteral, is Expr.SelfReference -> Unit
        }
    }
    visit(this)
    return names
}
