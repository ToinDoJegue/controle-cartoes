package com.controlecartoes.app.dados

import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import kotlinx.coroutines.flow.MutableStateFlow
import java.time.LocalDate
import java.time.YearMonth

/** Avisa as telas que algo mudou no banco de dados. */
object Eventos {
    val mudancas = MutableStateFlow(0L)
    fun avisar() { mudancas.value = mudancas.value + 1 }
}

data class NotificacaoPendente(
    val id: Long, val pacote: String, val app: String, val titulo: String,
    val texto: String, val recebidoEm: Long, val tentativas: Int,
)

class BancoDados private constructor(private val contexto: Context) :
    SQLiteOpenHelper(contexto, "controle_cartoes.db", null, 4) {

    companion object {
        @Volatile private var instancia: BancoDados? = null
        fun get(ctx: Context): BancoDados =
            instancia ?: synchronized(this) {
                instancia ?: BancoDados(ctx.applicationContext).also { instancia = it }
            }
    }

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """CREATE TABLE transacoes (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                data TEXT NOT NULL, hora TEXT, banco TEXT NOT NULL, cartao_id INTEGER,
                estabelecimento TEXT NOT NULL, chave TEXT NOT NULL, valor REAL NOT NULL,
                categoria TEXT NOT NULL, tipo TEXT NOT NULL, fonte TEXT NOT NULL,
                parcela_atual INTEGER, parcela_total INTEGER, fatura TEXT,
                revisar INTEGER NOT NULL DEFAULT 0, texto_original TEXT,
                criado_em INTEGER NOT NULL)"""
        )
        db.execSQL("CREATE INDEX idx_tx_data ON transacoes(data)")
        db.execSQL("CREATE INDEX idx_tx_fatura ON transacoes(cartao_id, fatura)")
        db.execSQL("CREATE INDEX idx_tx_chave ON transacoes(chave)")
        db.execSQL(
            """CREATE TABLE estabelecimentos (
                chave TEXT PRIMARY KEY, exemplo TEXT NOT NULL, nome_amigavel TEXT,
                categoria TEXT NOT NULL, usos INTEGER NOT NULL DEFAULT 0, atualizado_em INTEGER NOT NULL)"""
        )
        db.execSQL(
            """CREATE TABLE cartoes (
                id INTEGER PRIMARY KEY AUTOINCREMENT, nome TEXT NOT NULL, banco TEXT NOT NULL,
                dia_fechamento INTEGER NOT NULL, dia_vencimento INTEGER NOT NULL,
                final TEXT, oculto INTEGER NOT NULL DEFAULT 0)"""
        )
        db.execSQL("CREATE TABLE categorias (nome TEXT PRIMARY KEY)")
        db.execSQL(
            """CREATE TABLE pendentes (
                id INTEGER PRIMARY KEY AUTOINCREMENT, pacote TEXT NOT NULL, app TEXT NOT NULL,
                titulo TEXT NOT NULL, texto TEXT NOT NULL, recebido_em INTEGER NOT NULL,
                tentativas INTEGER NOT NULL DEFAULT 0)"""
        )
        CATEGORIAS_PADRAO.forEach { db.execSQL("INSERT INTO categorias(nome) VALUES (?)", arrayOf(it)) }
        db.insert("cartoes", null, ContentValues().apply {
            put("nome", "Cartão Inter"); put("banco", "Inter")
            put("dia_fechamento", 0); put("dia_vencimento", 0)
        })
        criarRelatorios(db)
        criarLimites(db)
    }

    private fun criarLimites(db: SQLiteDatabase) {
        db.execSQL("CREATE TABLE IF NOT EXISTS limites (categoria TEXT PRIMARY KEY, valor REAL NOT NULL, aviso_pct INTEGER NOT NULL DEFAULT 80)")
    }

    // ---------------- Limites ----------------

    fun limites(): List<Limite> =
        readableDatabase.query("limites", null, null, null, null, null, "categoria").use { c ->
            buildList { while (c.moveToNext()) add(Limite(c.str("categoria")!!, c.getDouble(c.getColumnIndexOrThrow("valor")), c.int("aviso_pct")!!)) }
        }

    fun salvarLimite(l: Limite) {
        writableDatabase.insertWithOnConflict("limites", null, ContentValues().apply {
            put("categoria", l.categoria); put("valor", l.valor); put("aviso_pct", l.avisoPct)
        }, SQLiteDatabase.CONFLICT_REPLACE)
        mudou()
    }

    fun excluirLimite(categoria: String) {
        writableDatabase.delete("limites", "categoria = ?", arrayOf(categoria))
        mudou()
    }

    private fun criarRelatorios(db: SQLiteDatabase) {
        db.execSQL(
            """CREATE TABLE IF NOT EXISTS relatorios (
                id INTEGER PRIMARY KEY AUTOINCREMENT, criado_em INTEGER NOT NULL,
                inicio TEXT NOT NULL, fim TEXT NOT NULL, titulo TEXT NOT NULL,
                dados TEXT NOT NULL, analise TEXT, remoto INTEGER NOT NULL DEFAULT 0,
                inclui_ocultos INTEGER NOT NULL DEFAULT 0)"""
        )
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        if (oldVersion < 2) criarRelatorios(db)
        if (oldVersion < 3) criarLimites(db)
        if (oldVersion < 4) {
            db.execSQL("ALTER TABLE cartoes ADD COLUMN final TEXT")
            db.execSQL("ALTER TABLE cartoes ADD COLUMN oculto INTEGER NOT NULL DEFAULT 0")
            db.execSQL("ALTER TABLE relatorios ADD COLUMN inclui_ocultos INTEGER NOT NULL DEFAULT 0")
        }
    }

    /** Avisa as telas e, no celular principal, agenda o backup para daqui a pouco. */
    private fun mudou() {
        Eventos.avisar()
        com.controlecartoes.app.tarefas.Agendador.backupEmBreve(contexto)
        com.controlecartoes.app.alertas.Limites.verificarEmSegundoPlano(contexto)
    }

    // ---------------- Relatórios ----------------

    private fun Cursor.relatorio() = Relatorio(
        id = long("id")!!, criadoEm = long("criado_em")!!,
        inicio = LocalDate.parse(str("inicio")), fim = LocalDate.parse(str("fim")),
        titulo = str("titulo")!!, dados = str("dados")!!, analise = str("analise"), remoto = int("remoto") == 1,
        incluiOcultos = int("inclui_ocultos") == 1,
    )

    fun relatorios(): List<Relatorio> =
        readableDatabase.query("relatorios", null, null, null, null, null, "criado_em DESC").use { c ->
            buildList { while (c.moveToNext()) add(c.relatorio()) }
        }

    fun salvarRelatorio(r: Relatorio): Long {
        val v = ContentValues().apply {
            put("criado_em", r.criadoEm); put("inicio", r.inicio.toString()); put("fim", r.fim.toString())
            put("titulo", r.titulo); put("dados", r.dados); put("analise", r.analise); put("remoto", if (r.remoto) 1 else 0)
            put("inclui_ocultos", if (r.incluiOcultos) 1 else 0)
        }
        val id = if (r.id == 0L) writableDatabase.insert("relatorios", null, v)
        else { writableDatabase.update("relatorios", v, "id = ?", arrayOf(r.id.toString())); r.id }
        mudou()
        return id
    }

    fun excluirRelatorio(id: Long) {
        writableDatabase.delete("relatorios", "id = ?", arrayOf(id.toString()))
        mudou()
    }

    // ---------------- Transações ----------------

    private fun Transacao.valores() = ContentValues().apply {
        put("data", data.toString()); put("hora", hora); put("banco", banco)
        if (cartaoId != null) put("cartao_id", cartaoId) else putNull("cartao_id")
        put("estabelecimento", estabelecimento); put("chave", chave); put("valor", valor)
        put("categoria", categoria); put("tipo", tipo); put("fonte", fonte)
        if (parcelaAtual != null) put("parcela_atual", parcelaAtual) else putNull("parcela_atual")
        if (parcelaTotal != null) put("parcela_total", parcelaTotal) else putNull("parcela_total")
        put("fatura", fatura?.toString()); put("revisar", if (revisar) 1 else 0)
        put("texto_original", textoOriginal)
    }

    private fun Cursor.str(c: String): String? = getColumnIndexOrThrow(c).let { if (isNull(it)) null else getString(it) }
    private fun Cursor.int(c: String): Int? = getColumnIndexOrThrow(c).let { if (isNull(it)) null else getInt(it) }
    private fun Cursor.long(c: String): Long? = getColumnIndexOrThrow(c).let { if (isNull(it)) null else getLong(it) }

    private fun Cursor.transacao() = Transacao(
        id = long("id")!!,
        data = LocalDate.parse(str("data")),
        hora = str("hora"),
        banco = str("banco")!!,
        cartaoId = long("cartao_id"),
        estabelecimento = str("estabelecimento")!!,
        valor = getDouble(getColumnIndexOrThrow("valor")),
        categoria = str("categoria")!!,
        tipo = str("tipo")!!,
        fonte = str("fonte")!!,
        parcelaAtual = int("parcela_atual"),
        parcelaTotal = int("parcela_total"),
        fatura = str("fatura")?.let { YearMonth.parse(it) },
        revisar = int("revisar") == 1,
        textoOriginal = str("texto_original"),
    )

    private fun consultarTx(where: String?, args: Array<String>?): List<Transacao> =
        readableDatabase.query("transacoes", null, where, args, null, null, "data DESC, id DESC").use { c ->
            buildList { while (c.moveToNext()) add(c.transacao()) }
        }

    fun inserir(t: Transacao): Long {
        val v = t.valores().apply { put("criado_em", System.currentTimeMillis()) }
        return writableDatabase.insert("transacoes", null, v).also { mudou() }
    }

    fun inserirVarias(lista: List<Transacao>) {
        val db = writableDatabase
        db.beginTransaction()
        try {
            lista.forEach { db.insert("transacoes", null, it.valores().apply { put("criado_em", System.currentTimeMillis()) }) }
            db.setTransactionSuccessful()
        } finally { db.endTransaction() }
        mudou()
    }

    fun atualizar(t: Transacao) {
        writableDatabase.update("transacoes", t.valores(), "id = ?", arrayOf(t.id.toString()))
        mudou()
    }

    fun excluir(id: Long) {
        writableDatabase.delete("transacoes", "id = ?", arrayOf(id.toString()))
        mudou()
    }

    fun excluirVarias(ids: List<Long>) {
        if (ids.isEmpty()) return
        val db = writableDatabase
        db.beginTransaction()
        try {
            ids.forEach { db.delete("transacoes", "id = ?", arrayOf(it.toString())) }
            db.setTransactionSuccessful()
        } finally { db.endTransaction() }
        mudou()
    }

    fun transacao(id: Long) = consultarTx("id = ?", arrayOf(id.toString())).firstOrNull()

    fun porFatura(cartaoId: Long, fatura: YearMonth) =
        consultarTx("tipo = ? AND cartao_id = ? AND fatura = ?", arrayOf(Tipos.CARTAO, cartaoId.toString(), fatura.toString()))

    fun porPeriodo(inicio: LocalDate, fim: LocalDate) =
        consultarTx("data >= ? AND data <= ?", arrayOf(inicio.toString(), fim.toString()))

    fun paraRevisar() = consultarTx("revisar = 1", null)

    fun contarTransacoes(): Int =
        readableDatabase.rawQuery("SELECT COUNT(*) FROM transacoes", null).use { it.moveToFirst(); it.getInt(0) }

    fun contarRevisar(): Int =
        readableDatabase.rawQuery("SELECT COUNT(*) FROM transacoes WHERE revisar = 1", null).use { it.moveToFirst(); it.getInt(0) }

    fun porChave(chave: String) = consultarTx("chave = ?", arrayOf(chave))

    fun todas() = consultarTx(null, null)

    fun definirCategoria(ids: List<Long>, categoria: String) {
        if (ids.isEmpty()) return
        val db = writableDatabase
        db.beginTransaction()
        try {
            ids.forEach { db.update("transacoes", ContentValues().apply { put("categoria", categoria); put("revisar", 0) }, "id = ?", arrayOf(it.toString())) }
            db.setTransactionSuccessful()
        } finally { db.endTransaction() }
        mudou()
    }

    fun faturasExistentes(cartaoId: Long): List<YearMonth> =
        readableDatabase.rawQuery(
            "SELECT DISTINCT fatura FROM transacoes WHERE tipo = ? AND cartao_id = ? AND fatura IS NOT NULL ORDER BY fatura",
            arrayOf(Tipos.CARTAO, cartaoId.toString())
        ).use { c -> buildList { while (c.moveToNext()) add(YearMonth.parse(c.getString(0))) } }

    // ---------------- Cartões ----------------

    fun cartoes(): List<Cartao> =
        readableDatabase.query("cartoes", null, null, null, null, null, "id").use { c ->
            buildList {
                while (c.moveToNext()) add(
                    Cartao(c.long("id")!!, c.str("nome")!!, c.str("banco")!!, c.int("dia_fechamento")!!, c.int("dia_vencimento")!!,
                        c.str("final"), c.int("oculto") == 1)
                )
            }
        }

    fun salvarCartao(k: Cartao): Long {
        val v = ContentValues().apply {
            put("nome", k.nome); put("banco", k.banco)
            put("dia_fechamento", k.diaFechamento); put("dia_vencimento", k.diaVencimento)
            put("final", k.final?.ifBlank { null }); put("oculto", if (k.oculto) 1 else 0)
        }
        val id = if (k.id == 0L) writableDatabase.insert("cartoes", null, v)
        else { writableDatabase.update("cartoes", v, "id = ?", arrayOf(k.id.toString())); k.id }
        mudou()
        return id
    }

    fun excluirCartao(id: Long) {
        writableDatabase.delete("cartoes", "id = ?", arrayOf(id.toString()))
        mudou()
    }

    /** Cartão pelos 4 últimos dígitos citados na notificação, se houver; senão o mais provável do banco. */
    fun cartaoPara(banco: String, finalCartao: String?): Cartao? {
        val f = finalCartao?.filter(Char::isDigit)?.takeLast(4)?.takeIf { it.length == 4 }
        if (f != null) cartoes().firstOrNull { it.final == f }?.let { return it }
        return cartaoDoBanco(banco)
    }

    /** Cartão mais provável para um banco (pelo nome), ou o primeiro. */
    fun cartaoDoBanco(banco: String): Cartao? {
        val lista = cartoes()
        val b = Normalizador.semAcentos(banco).lowercase()
        return lista.firstOrNull { Normalizador.semAcentos(it.banco).lowercase().let { n -> b.contains(n) || n.contains(b) } }
            ?: lista.firstOrNull()
    }

    /** Recalcula a fatura das compras de cartão vindas de notificação/manual (após mudar o fechamento). */
    fun recalcularFaturas(cartao: Cartao) {
        val lista = consultarTx(
            "tipo = ? AND cartao_id = ? AND fonte IN (?, ?, ?)",
            arrayOf(Tipos.CARTAO, cartao.id.toString(), Fontes.NOTIFICACAO, Fontes.MANUAL, Fontes.PLANILHA)
        )
        val db = writableDatabase
        db.beginTransaction()
        try {
            lista.forEach { t ->
                db.update("transacoes", ContentValues().apply { put("fatura", Normalizador.faturaDe(t.data, cartao).toString()) },
                    "id = ?", arrayOf(t.id.toString()))
            }
            db.setTransactionSuccessful()
        } finally { db.endTransaction() }
        mudou()
    }

    // ---------------- Categorias ----------------

    fun categorias(): List<String> =
        readableDatabase.rawQuery("SELECT nome FROM categorias ORDER BY nome COLLATE LOCALIZED", null).use { c ->
            buildList { while (c.moveToNext()) add(c.getString(0)) }
        }

    fun adicionarCategoria(nome: String) {
        val n = nome.trim()
        if (n.isEmpty()) return
        writableDatabase.insertWithOnConflict("categorias", null, ContentValues().apply { put("nome", n) }, SQLiteDatabase.CONFLICT_IGNORE)
        mudou()
    }

    fun removerCategoria(nome: String) {
        writableDatabase.delete("categorias", "nome = ?", arrayOf(nome))
        mudou()
    }

    // ---------------- Memória de estabelecimentos ----------------

    fun regras(): List<RegraEstabelecimento> =
        readableDatabase.query("estabelecimentos", null, null, null, null, null, "chave").use { c ->
            buildList {
                while (c.moveToNext()) add(
                    RegraEstabelecimento(c.str("chave")!!, c.str("exemplo")!!, c.str("nome_amigavel"), c.str("categoria")!!, c.int("usos")!!)
                )
            }
        }

    fun salvarRegra(r: RegraEstabelecimento) {
        writableDatabase.insertWithOnConflict("estabelecimentos", null, ContentValues().apply {
            put("chave", r.chave); put("exemplo", r.exemplo); put("nome_amigavel", r.nomeAmigavel?.ifBlank { null })
            put("categoria", r.categoria); put("usos", r.usos); put("atualizado_em", System.currentTimeMillis())
        }, SQLiteDatabase.CONFLICT_REPLACE)
        mudou()
    }

    fun excluirRegra(chave: String) {
        writableDatabase.delete("estabelecimentos", "chave = ?", arrayOf(chave))
        mudou()
    }

    fun registrarUso(chave: String) {
        writableDatabase.execSQL("UPDATE estabelecimentos SET usos = usos + 1 WHERE chave = ?", arrayOf(chave))
    }

    // ---------------- Notificações pendentes ----------------

    fun adicionarPendente(pacote: String, app: String, titulo: String, texto: String) {
        writableDatabase.insert("pendentes", null, ContentValues().apply {
            put("pacote", pacote); put("app", app); put("titulo", titulo); put("texto", texto)
            put("recebido_em", System.currentTimeMillis()); put("tentativas", 0)
        })
    }

    fun pendentes(): List<NotificacaoPendente> =
        readableDatabase.query("pendentes", null, null, null, null, null, "id").use { c ->
            buildList {
                while (c.moveToNext()) add(
                    NotificacaoPendente(c.long("id")!!, c.str("pacote")!!, c.str("app")!!, c.str("titulo")!!,
                        c.str("texto")!!, c.long("recebido_em")!!, c.int("tentativas")!!)
                )
            }
        }

    fun removerPendente(id: Long) { writableDatabase.delete("pendentes", "id = ?", arrayOf(id.toString())) }

    fun falhouPendente(id: Long) {
        writableDatabase.execSQL("UPDATE pendentes SET tentativas = tentativas + 1 WHERE id = ?", arrayOf(id))
    }

    // ---------------- Backup ----------------

    /**
     * Troca tudo pelo conteúdo de um backup. Com [espelho] = true (modo Acompanhamento),
     * os relatórios gerados neste celular são mantidos e os do celular principal são trocados.
     */
    fun substituirTudo(
        tx: List<Transacao>, regras: List<RegraEstabelecimento>, cartoes: List<Cartao>, categorias: List<String>,
        relatorios: List<Relatorio>, limites: List<Limite>?, espelho: Boolean,
    ) {
        val db = writableDatabase
        db.beginTransaction()
        try {
            listOf("transacoes", "estabelecimentos", "cartoes", "categorias").forEach { db.delete(it, null, null) }
            if (limites != null) {
                db.delete("limites", null, null)
                limites.forEach { l -> db.insert("limites", null, ContentValues().apply { put("categoria", l.categoria); put("valor", l.valor); put("aviso_pct", l.avisoPct) }) }
            }
            if (espelho) db.delete("relatorios", "remoto = 1", null) else db.delete("relatorios", null, null)
            relatorios.forEach { r ->
                db.insert("relatorios", null, ContentValues().apply {
                    put("criado_em", r.criadoEm); put("inicio", r.inicio.toString()); put("fim", r.fim.toString())
                    put("titulo", r.titulo); put("dados", r.dados); put("analise", r.analise); put("remoto", if (espelho) 1 else 0)
                    put("inclui_ocultos", if (r.incluiOcultos) 1 else 0)
                })
            }
            cartoes.forEach { k ->
                db.insert("cartoes", null, ContentValues().apply {
                    put("id", k.id); put("nome", k.nome); put("banco", k.banco)
                    put("dia_fechamento", k.diaFechamento); put("dia_vencimento", k.diaVencimento)
                    put("final", k.final?.ifBlank { null }); put("oculto", if (k.oculto) 1 else 0)
                })
            }
            categorias.forEach { db.insert("categorias", null, ContentValues().apply { put("nome", it) }) }
            regras.forEach { r ->
                db.insert("estabelecimentos", null, ContentValues().apply {
                    put("chave", r.chave); put("exemplo", r.exemplo); put("nome_amigavel", r.nomeAmigavel)
                    put("categoria", r.categoria); put("usos", r.usos); put("atualizado_em", System.currentTimeMillis())
                })
            }
            tx.forEach { t -> db.insert("transacoes", null, t.valores().apply { put("id", t.id); put("criado_em", System.currentTimeMillis()) }) }
            db.setTransactionSuccessful()
        } finally { db.endTransaction() }
        Eventos.avisar()
    }
}
