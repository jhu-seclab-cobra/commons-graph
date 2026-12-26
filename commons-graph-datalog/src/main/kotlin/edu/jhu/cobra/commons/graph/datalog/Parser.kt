package edu.jhu.cobra.commons.graph.datalog

internal class Parser(source: CharSequence) {
    private val tokens = Tokenizer(source)
    private var token = tokens.next()
    private var following = tokens.next()
    private val pending = ArrayDeque<Token>()

    fun parse(): Program {
        val declarations = linkedMapOf<String, List<Column>>()
        val rules = mutableListOf<Rule>()
        while (token.kind != TokenKind.END) {
            if (take(".")) {
                expect("decl")
                val name = identifier()
                val names = HashSet<String>()
                val columns = arguments { column(names) }
                if (declarations.put(name.text, columns) != null) name.fail("Repeated declaration ${name.text}")
            } else {
                val name = identifier()
                val head = Atom(name.text, arguments(::expression), name.line)
                val body = if (take(":-")) commaSeparated(::literal) else emptyList()
                expect(".")
                rules.add(Rule(head, body))
            }
        }
        for (rule in rules) {
            if (rule.head.name !in declarations) {
                throw DatalogProgramException("Undeclared head ${rule.head.name}", rule.head.line)
            }
        }
        return Program(declarations, rules)
    }

    private fun column(names: MutableSet<String>): Column {
        val name = identifier()
        if (!names.add(name.text)) name.fail("Repeated column name")
        expect(":")
        val type = when {
            take("symbol") -> ColumnType.SYMBOL
            take("number") -> ColumnType.NUMBER
            else -> token.fail("Expected symbol or number")
        }
        return Column(name.text, type)
    }

    private fun literal(): Literal {
        if (take("!")) return Negation(atom())
        if (isCall() && isStandaloneCall()) return atom()
        val left = expression()
        val operator = token
        if (operator.kind != TokenKind.PUNCTUATION || operator.text !in COMPARISONS) {
            operator.fail("Expected comparison")
        }
        advance()
        val operation = if (token.kind == TokenKind.NAME) OPERATIONS[token.text] else null
        if (operation == null || operator.text != "=" || !hasAggregateColon(operation)) {
            return Comparison(left, operator.text, expression())
        }
        if (left !is Variable) operator.fail("Expected an aggregate result variable")
        return aggregate(left, operation)
    }

    private fun aggregate(left: Variable, operation: Operation): Aggregate {
        val operator = token
        advance()
        val operand = if (operation == Operation.COUNT) null else term()
        if (operand == Wildcard || operand is Constant && operand.value !is Long) operator.fail("Expected numeric operand")
        expect(":")
        expect("{")
        val input = atom()
        expect("}")
        return Aggregate(left, operation, operand, input)
    }

    private fun isCall(): Boolean =
        token.kind == TokenKind.NAME && following.kind == TokenKind.PUNCTUATION && following.text == "("

    // A bare call is an atom even if its name is also a functor. Ignore punctuation inside strings.
    private fun isStandaloneCall(): Boolean {
        if (token.text !in FUNCTORS) return true
        var depth = 1
        var offset = 0
        while (depth > 0) {
            val next = peek(offset++)
            if (next.kind == TokenKind.END) next.fail("Expected )")
            if (next.kind != TokenKind.PUNCTUATION) continue
            when (next.text) {
                "(" -> depth++
                ")" -> depth--
            }
        }
        val after = peek(offset)
        return after.kind == TokenKind.PUNCTUATION && (after.text == "," || after.text == ".")
    }

    private fun hasAggregateColon(operation: Operation): Boolean {
        val separator = when {
            operation == Operation.COUNT -> following
            following.kind == TokenKind.PUNCTUATION && following.text == "-" -> peek(1)
            else -> peek(0)
        }
        return separator.kind == TokenKind.PUNCTUATION && separator.text == ":"
    }

    private fun peek(offset: Int): Token {
        while (pending.size <= offset) pending.addLast(tokens.next())
        return pending[offset]
    }

    // Emit postfix instructions so nesting in the caller's text does not consume the JVM stack.
    private fun expression(): Term {
        val code = ArrayList<Instruction>()
        val parse = DeepRecursiveFunction<Int, Unit> { precedence ->
            primary(code)
            while (token.kind == TokenKind.PUNCTUATION) {
                val operator = INFIX[token.text]?.takeIf { it.precedence >= precedence } ?: break
                advance()
                callRecursive(operator.precedence + 1)
                code.add(operator)
            }
        }
        parse(0)
        return if (code.size == 1) code.single() as Term else Expression(code)
    }

    private suspend fun DeepRecursiveScope<Int, Unit>.primary(code: MutableList<Instruction>) {
        when {
            take("(") -> {
                callRecursive(0)
                expect(")")
            }
            following.kind != TokenKind.NUMBER && take("-") -> {
                callRecursive(UNARY_PRECEDENCE)
                code.add(Operator.NEGATE)
            }
            isCall() -> {
                val function = FUNCTORS[token.text] ?: token.fail("Unknown functor")
                advance()
                expect("(")
                for (i in function.inputs.indices) {
                    if (i > 0) expect(",")
                    callRecursive(0)
                }
                expect(")")
                code.add(function)
            }
            token.kind == TokenKind.NAME && token.text == "_" -> token.fail("Expected an expression")
            else -> code.add(term())
        }
    }

    private fun atom(): Atom {
        val name = identifier()
        return Atom(name.text, arguments(::term), name.line)
    }

    private fun term(): Term = when {
        token.kind == TokenKind.TEXT -> Constant(advance().text)
        take("_") -> Wildcard
        token.kind == TokenKind.NAME -> Variable(advance().text)
        else -> {
            val sign = if (take("-")) "-" else ""
            val value = token
            if (value.kind != TokenKind.NUMBER) value.fail("Expected a term")
            advance()
            Constant("$sign${value.text}".toLongOrNull() ?: value.fail("Invalid number"))
        }
    }

    private fun <T> arguments(parseItem: () -> T): List<T> {
        expect("(")
        if (take(")")) return emptyList()
        val items = commaSeparated(parseItem)
        expect(")")
        return items
    }

    private fun <T> commaSeparated(parseItem: () -> T): List<T> = buildList {
        do {
            add(parseItem())
        } while (take(","))
    }

    private fun identifier(): Token {
        if (token.kind != TokenKind.NAME || !isIdentifier(token.text)) token.fail("Expected identifier")
        return advance()
    }

    private fun expect(text: String) {
        if (!take(text)) token.fail("Expected $text")
    }

    private fun take(text: String): Boolean {
        if (token.kind == TokenKind.TEXT || token.text != text) return false
        advance()
        return true
    }

    private fun advance(): Token {
        val current = token
        token = following
        following = pending.removeFirstOrNull() ?: tokens.next()
        return current
    }
}

// Operators and aggregation names are fixed by the grammar.
private val COMPARISONS = setOf("=", "!=", "<", "<=", ">", ">=")
private val OPERATIONS = Operation.entries.associateBy { it.name.lowercase() }

// Unary negation binds above multiplication and division.
private const val UNARY_PRECEDENCE = 3
private val INFIX = mapOf(
    "+" to Operator.ADD, "-" to Operator.SUBTRACT, "*" to Operator.MULTIPLY,
    "/" to Operator.DIVIDE, "%" to Operator.REMAINDER,
)
private val FUNCTORS = mapOf(
    "cat" to Operator.CAT, "strlen" to Operator.LENGTH, "substr" to Operator.SLICE, "to_number" to Operator.TO_NUMBER,
)
