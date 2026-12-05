package com.example.bridge.docs

import com.example.bridge.http.LocalHttpServer
import com.example.data.AuthorizedFolderEntity

object AgentsDocGenerator {
    fun generate(folders: List<AuthorizedFolderEntity>): String {
        val exampleFolder = folders.firstOrNull()?.alias ?: "notas"
        val foldersSection = if (folders.isEmpty()) {
            "- Nenhuma pasta autorizada ainda (o usuário autoriza pasta por pasta na aba **Permissões**)."
        } else {
            folders.joinToString("\n") { "- `${it.alias}` (${it.displayName})" }
        }

        return """
# AGENTS.md — Ponte Local do Aparelho (OpenCode)

Este aparelho expõe uma ponte HTTP estritamente local em `http://${LocalHttpServer.HOST}:${LocalHttpServer.DEFAULT_PORT}`, desligada por padrão e controlada manualmente pelo usuário no aplicativo **Ponte Local**.

## 1. Autenticação obrigatória

Toda chamada HTTP — inclusive `GET /app/help` — exige o token aleatório da sessão atual no cabeçalho `Authorization: Bearer <TOKEN>` (ou `X-Bridge-Token: <TOKEN>`).

```bash
export BRIDGE_URL="http://${LocalHttpServer.HOST}:${LocalHttpServer.DEFAULT_PORT}"
export BRIDGE_TOKEN="<cole-aqui-o-token-copiado-do-app>"
```

## 2. Descoberta e status

```bash
# Lista todos os endpoints, parâmetros e regras de segurança
curl -sS -H "Authorization: Bearer ${'$'}BRIDGE_TOKEN" "${'$'}BRIDGE_URL/app/help"

# Status dos módulos e permissões ativas
curl -sS -H "Authorization: Bearer ${'$'}BRIDGE_TOKEN" "${'$'}BRIDGE_URL/app/status"
```

## 3. Acessibilidade e tela (`/screen/*`)

```bash
# Ler estrutura da tela em JSON com coordenadas (senhas e token são ocultados)
curl -sS -H "Authorization: Bearer ${'$'}BRIDGE_TOKEN" "${'$'}BRIDGE_URL/screen/tree"

# Tocar por texto visível ou por coordenadas
curl -sS -X POST -H "Authorization: Bearer ${'$'}BRIDGE_TOKEN" \
  -H "Content-Type: application/json" \
  -d '{"text":"Enviar","exact":false,"index":0}' \
  "${'$'}BRIDGE_URL/screen/tap"

curl -sS -X POST -H "Authorization: Bearer ${'$'}BRIDGE_TOKEN" \
  -H "Content-Type: application/json" \
  -d '{"x":540,"y":1200}' \
  "${'$'}BRIDGE_URL/screen/tap"

# Digitar texto (no campo em foco ou informando targetText)
curl -sS -X POST -H "Authorization: Bearer ${'$'}BRIDGE_TOKEN" \
  -H "Content-Type: application/json" \
  -d '{"text":"Olá do OpenCode","targetText":"Pesquisar"}' \
  "${'$'}BRIDGE_URL/screen/type"

# Deslizar (swipe)
curl -sS -X POST -H "Authorization: Bearer ${'$'}BRIDGE_TOKEN" \
  -H "Content-Type: application/json" \
  -d '{"x1":540,"y1":1600,"x2":540,"y2":450,"durationMs":300}' \
  "${'$'}BRIDGE_URL/screen/swipe"

# Teclas de sistema: Voltar e Início
curl -sS -X POST -H "Authorization: Bearer ${'$'}BRIDGE_TOKEN" "${'$'}BRIDGE_URL/screen/back"
curl -sS -X POST -H "Authorization: Bearer ${'$'}BRIDGE_TOKEN" "${'$'}BRIDGE_URL/screen/home"

# Captura de tela em PNG (Android 11+)
curl -sS -H "Authorization: Bearer ${'$'}BRIDGE_TOKEN" \
  "${'$'}BRIDGE_URL/screen/screenshot" --output screenshot.png
```

## 4. Interações do aparelho (`/device/*`)

```bash
# Notificação local
curl -sS -X POST -H "Authorization: Bearer ${'$'}BRIDGE_TOKEN" \
  -H "Content-Type: application/json" \
  -d '{"title":"Tarefa concluída","message":"Build finalizado."}' \
  "${'$'}BRIDGE_URL/device/notify"

# Toast na tela
curl -sS -X POST -H "Authorization: Bearer ${'$'}BRIDGE_TOKEN" \
  -H "Content-Type: application/json" \
  -d '{"message":"Ação concluída","long":false}' \
  "${'$'}BRIDGE_URL/device/toast"

# Vibração (máx. 2000 ms)
curl -sS -X POST -H "Authorization: Bearer ${'$'}BRIDGE_TOKEN" \
  -H "Content-Type: application/json" \
  -d '{"durationMs":250,"amplitude":180}' \
  "${'$'}BRIDGE_URL/device/vibrate"

# Diálogo de três opções (aguarda escolha do usuário)
curl -sS -X POST -H "Authorization: Bearer ${'$'}BRIDGE_TOKEN" \
  -H "Content-Type: application/json" \
  -d '{"title":"Próximo passo","message":"Como deseja continuar?","options":["Aplicar","Revisar","Cancelar"]}' \
  "${'$'}BRIDGE_URL/device/dialog"

# Compartilhar texto (Share Sheet)
curl -sS -X POST -H "Authorization: Bearer ${'$'}BRIDGE_TOKEN" \
  -H "Content-Type: application/json" \
  -d '{"subject":"Resumo","text":"Relatório pronto."}' \
  "${'$'}BRIDGE_URL/device/share"

# Abrir link (somente http:// ou https://)
curl -sS -X POST -H "Authorization: Bearer ${'$'}BRIDGE_TOKEN" \
  -H "Content-Type: application/json" \
  -d '{"url":"https://developer.android.com"}' \
  "${'$'}BRIDGE_URL/device/open-link"

# Área de transferência (leitura recusa segredos e token)
curl -sS -H "Authorization: Bearer ${'$'}BRIDGE_TOKEN" "${'$'}BRIDGE_URL/device/clipboard"

curl -sS -X POST -H "Authorization: Bearer ${'$'}BRIDGE_TOKEN" \
  -H "Content-Type: application/json" \
  -d '{"label":"OpenCode","text":"texto copiado"}' \
  "${'$'}BRIDGE_URL/device/clipboard"
```

## 5. Arquivos por Storage Access Framework (`/files/*`)

Pastas autorizadas atualmente:
$foldersSection

**Escrever e apagar sempre pedem confirmação explícita do usuário.**

```bash
# Listar pastas autorizadas
curl -sS -H "Authorization: Bearer ${'$'}BRIDGE_TOKEN" "${'$'}BRIDGE_URL/files/folders"

# Listar arquivos em uma pasta
curl -sS -H "Authorization: Bearer ${'$'}BRIDGE_TOKEN" \
  "${'$'}BRIDGE_URL/files/list?folder=$exampleFolder&path="

# Ler arquivo texto UTF-8
curl -sS -H "Authorization: Bearer ${'$'}BRIDGE_TOKEN" \
  "${'$'}BRIDGE_URL/files/read?folder=$exampleFolder&path=nota.md"

# Escrever arquivo (pede confirmação)
curl -sS -X POST -H "Authorization: Bearer ${'$'}BRIDGE_TOKEN" \
  -H "Content-Type: application/json" \
  -d '{"folder":"$exampleFolder","path":"nota.md","content":"# Nota\nConteúdo","mimeType":"text/markdown"}' \
  "${'$'}BRIDGE_URL/files/write"

# Apagar arquivo (pede confirmação)
curl -sS -X DELETE -H "Authorization: Bearer ${'$'}BRIDGE_TOKEN" \
  -H "Content-Type: application/json" \
  -d '{"folder":"$exampleFolder","path":"antigo.txt"}' \
  "${'$'}BRIDGE_URL/files/delete"
```

## 6. Sensores, localização e lanterna (`/hardware/*`)

Cada módulo tem permissão própria e vem desligado por padrão:

```bash
# Sensores (acelerômetro, giroscópio, luz, etc.)
curl -sS -H "Authorization: Bearer ${'$'}BRIDGE_TOKEN" "${'$'}BRIDGE_URL/hardware/sensors"

# Localização
curl -sS -H "Authorization: Bearer ${'$'}BRIDGE_TOKEN" "${'$'}BRIDGE_URL/hardware/location"

# Lanterna
curl -sS -X POST -H "Authorization: Bearer ${'$'}BRIDGE_TOKEN" \
  -H "Content-Type: application/json" \
  -d '{"enabled":true}' \
  "${'$'}BRIDGE_URL/hardware/torch"
```

## 7. Regras de segurança

- Escuta apenas em `127.0.0.1:3090`, nunca exposta à rede externa.
- Recusa (HTTP 403) leitura de senhas, do token da sessão e de pastas/arquivos de credenciais (`.ssh`, `.aws`, `.gnupg`, `.env`, `credentials`, `credenciais`, `secrets`, `senhas`, `keystore`, `.pem`, `.key`, etc.).
- Toda ação que altera o aparelho é registrada no histórico do aplicativo.
- O usuário pode acionar **Parar tudo** na notificação ou no app a qualquer momento.
        """.trimIndent()
    }
}
