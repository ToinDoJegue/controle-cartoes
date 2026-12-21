package com.controlecartoes.app.ia

object Prompts {

    private fun blocoCategorias(categorias: List<String>, exemplos: String) = buildString {
        append("Categorias permitidas (use exatamente uma delas): ")
        append(categorias.joinToString(", "))
        append(".\n")
        if (exemplos.isNotBlank()) {
            append("O usuário já classificou estes estabelecimentos; siga o mesmo critério para nomes iguais ou parecidos:\n")
            append(exemplos)
            append("\n")
        }
    }

    fun notificacao(app: String, titulo: String, texto: String, categorias: List<String>, exemplos: String) = """
Você recebe uma notificação do app de banco "$app" no Brasil. Responda SOMENTE um objeto JSON:
{"transacao": true|false, "valor": número positivo, "entrada": true|false, "tipo": "cartao"|"pix"|"conta", "estabelecimento": "texto", "parcelas": número ou null, "categoria": "texto", "final_cartao": "1234" ou null}

Regras:
- "transacao" = false se NÃO for uma movimentação concluída: propaganda, oferta, fatura fechada/disponível, lembrete de vencimento, código de segurança, compra negada/recusada/cancelada, limite, login.
- "estabelecimento": copie EXATAMENTE como aparece no texto (nome da loja ou da pessoa do Pix), com maiúsculas, asteriscos e números. Não resuma, não traduza, não corrija.
- "entrada" = true para Pix recebido, transferência recebida, estorno, reembolso, depósito, salário, cashback. Pix enviado, pagamento e compra são saídas (entrada=false).
- "tipo": "cartao" para compra no cartão de crédito; "pix" para Pix; "conta" para débito, boleto, transferência ou outras movimentações da conta.
- "valor": o valor total em reais, sempre positivo, com ponto decimal (ex.: 1234.56).
- "parcelas": quantidade de parcelas se a compra for parcelada (ex.: "em 3x"), senão null.
- "final_cartao": os 4 últimos dígitos do cartão se o texto mencionar (ex.: "final 1234", "cartão final 1234", "•••• 1234"), como texto com 4 dígitos; senão null.
- "categoria": para entradas use "Receita".
${blocoCategorias(categorias, exemplos)}
Título: $titulo
Texto: $texto
""".trim()

    fun fatura(categorias: List<String>, exemplos: String, variasImagens: Boolean) = """
Extraia as movimentações deste documento financeiro (fatura de cartão de crédito ou extrato bancário brasileiro). Responda SOMENTE um objeto JSON:
{"banco": "texto ou null", "documento": "fatura"|"extrato", "vencimento": "YYYY-MM-DD ou null", "itens": [{"data": "YYYY-MM-DD", "estabelecimento": "texto", "valor": número positivo, "entrada": true|false, "tipo": "cartao"|"pix"|"conta", "parcela_atual": número ou null, "parcela_total": número ou null, "categoria": "texto"}]}

Regras:
- Inclua TODAS as linhas de lançamento, de todas as páginas/cartões (titular e adicionais), sem pular nenhuma.
- "estabelecimento": copie EXATAMENTE como impresso, completo, com asteriscos e números do jeito que aparece. Não abrevie, não traduza, não "limpe". Só retire o trecho da parcela (ex.: "PARC 03/10" ou "3/10"), que vai em parcela_atual/parcela_total.
- "valor": sempre positivo, com ponto decimal. "entrada" = true para estornos, créditos, reembolsos, cashback, Pix/transferências recebidas.
- Ignore linhas que não são lançamentos: total da fatura, saldo anterior, pagamento da fatura anterior ("PAGAMENTO EFETUADO", "PAGTO DEBITO AUTOMATICO" etc.), resumo, limite, pagamento mínimo, parcelamento da fatura oferecido, simulações.
- Inclua como lançamento: anuidade, IOF, juros, multa, encargos e tarifas que aparecem como item.
- HOJE é ${java.time.LocalDate.now().format(java.time.format.DateTimeFormatter.ofPattern("dd/MM/yyyy"))}. O documento é recente (deste mês ou dos últimos meses), a não ser que mostre claramente um ano diferente.
- "data": data da compra mostrada na linha. Faturas e apps de banco costumam mostrar só dia e mês (ex.: "12 DEZ", "12/12"): nesse caso use o ano que deixa a data mais recente SEM passar do vencimento (ou de hoje, se não houver vencimento). Nunca invente um ano antigo. Parcelas mantêm a data original da compra, que pode ser de meses antes.
- "vencimento": data de vencimento da fatura, se for fatura de cartão. Se aparecer sem ano, use a próxima ocorrência a partir das datas das compras (normalmente este mês ou o próximo).
- "tipo": "cartao" em fatura de cartão; em extrato use "pix" para Pix e "conta" para o resto.
- Para entradas use categoria "Receita".
${if (variasImagens) "- As imagens são partes do MESMO documento, possivelmente com trechos repetidos entre um print e outro: não duplique lançamentos que aparecem em duas imagens.\n" else ""}${blocoCategorias(categorias, exemplos)}
""".trim()
}
