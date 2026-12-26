package edu.jhu.cobra.commons.graph.datalog

internal class Parser(source: String) {
    private val tokens = Tokenizer(source)
    private var token = tokens.next()
    private var following = tokens.next()

    fun parse(): Program {
        val declarations = linkedMapOf<String, List<Column>>()
        val rules = mutableListOf<Rule>()
        while (token.kind != TokenKind.END) {
            if (take(".")) {
                expect("decl")
                val name = identifier()
                val columns = arguments(::column)
                if (declarations.put(name.text, columns) != null) name.fail("Repeated declaration ${name.text}")
                if (columns.distinctBy { it.name }.size != columns.size) name.fail("Repeated column name")
            } else {
                val head = atom()
                val body = if (take(":-")) commaSeparated(::literal) else emptyList()
                expect(".")
                rules.add(Rule(head, body))
            }
        }
        return Program(declarations, rules)
    }

    private fun column(): Column {
        val name = identifier()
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
        if (token.kind == TokenKind.NAME && following.text == "(") return atom()
        val left = term()
        val operator = token
        if (operator.kind != TokenKind.PUNCTUATION || operator.text !in COMPARISONS) {
            operator.fail("Expected comparison")
        }
        advance()
        val operation = if (token.kind == TokenKind.NAME) OPERATIONS[token.text] else null
        if (operation == null || operator.text != "=") return Comparison(left, operator.text, term())
        if (left !is Variable) operator.fail("Expected an aggregate result variable")
        advance()
        val operand = if (operation == Operation.COUNT) null else term()
        expect(":")
        expect("{")
        val input = atom()
        expect("}")
        return Aggregate(left, operation, operand, input)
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
        following = tokens.next()
        return current
    }
}

// Operators and aggregation names are fixed by the grammar.
private val COMPARISONS = setOf("=", "!=", "<", "<=", ">", ">=")
private val OPERATIONS = Operation.entries.associateBy { it.name.lowercase() }
