# AGENTS.md — Ponte Local do Aparelho (OpenCode)

Este aparelho expõe uma ponte HTTP estritamente local em `http://127.0.0.1:3090`, desligada por padrão e controlada manualmente pelo usuário no aplicativo **Ponte Local**.

## 1. Autenticação obrigatória

Toda chamada HTTP — inclusive `GET /app/help` — exige o token aleatório da sessão atual no cabeçalho `Authorization: Bearer <TOKEN>` (ou `X-Bridge-Token: <TOKEN>`).

Defina a variável de ambiente no shell antes de executar comandos:

```bash
export BRIDGE_URL="http://127.0.0.1:3090"
export BRIDGE_TOKEN="<cole-o-token-da-sessao-atual>"
```

## 2. Descoberta de endpoints

Sempre consulte `/app/help` ou `/app/status` para verificar quais módulos e permissões estão ativos no momento:

```bash
curl -sS -H "Authorization: Bearer $BRIDGE_TOKEN" "$BRIDGE_URL/app/help"
curl -sS -H "Authorization: Bearer $BRIDGE_TOKEN" "$BRIDGE_URL/app/status"
```

## 3. Acessibilidade e tela (`/screen/*`)

Requer que o serviço **Ponte Local — Automação** esteja habilitado em Acessibilidade.

```bash
# Ler estrutura da tela em JSON com coordenadas (senhas e tokens são ocultados)
curl -sS -H "Authorization: Bearer $BRIDGE_TOKEN" "$BRIDGE_URL/screen/tree"

# Tocar por texto visível (ou por coordenadas x/y)
curl -sS -X POST -H "Authorization: Bearer $BRIDGE_TOKEN" \
  -H "Content-Type: application/json" \
  -d '{"text":"Enviar","exact":false,"index":0}' \
  "$BRIDGE_URL/screen/tap"

curl -sS -X POST -H "Authorization: Bearer $BRIDGE_TOKEN" \
  -H "Content-Type: application/json" \
  -d '{"x":540,"y":1200}' \
  "$BRIDGE_URL/screen/tap"

# Digitar texto (no campo focado ou localizando por targetText)
curl -sS -X POST -H "Authorization: Bearer $BRIDGE_TOKEN" \
  -H "Content-Type: application/json" \
  -d '{"text":"Olá do OpenCode","targetText":"Pesquisar"}' \
  "$BRIDGE_URL/screen/type"

# Deslizar (swipe)
curl -sS -X POST -H "Authorization: Bearer $BRIDGE_TOKEN" \
  -H "Content-Type: application/json" \
  -d '{"x1":540,"y1":1600,"x2":540,"y2":450,"durationMs":300}' \
  "$BRIDGE_URL/screen/swipe"

# Teclas de sistema: Voltar e Início
curl -sS -X POST -H "Authorization: Bearer $BRIDGE_TOKEN" "$BRIDGE_URL/screen/back"
curl -sS -X POST -H "Authorization: Bearer $BRIDGE_TOKEN" "$BRIDGE_URL/screen/home"

# Captura de tela em PNG (Android 11+)
curl -sS -H "Authorization: Bearer $BRIDGE_TOKEN" \
  "$BRIDGE_URL/screen/screenshot" --output screenshot.png
```

## 4. Interações do aparelho (`/device/*`)

```bash
# Notificação local
curl -sS -X POST -H "Authorization: Bearer $BRIDGE_TOKEN" \
  -H "Content-Type: application/json" \
  -d '{"title":"Build concluído","message":"Todos os testes passaram."}' \
  "$BRIDGE_URL/device/notify"

# Toast na tela
curl -sS -X POST -H "Authorization: Bearer $BRIDGE_TOKEN" \
  -H "Content-Type: application/json" \
  -d '{"message":"Ação executada","long":false}' \
  "$BRIDGE_URL/device/toast"

# Vibração (máx. 2000 ms)
curl -sS -X POST -H "Authorization: Bearer $BRIDGE_TOKEN" \
  -H "Content-Type: application/json" \
  -d '{"durationMs":250,"amplitude":180}' \
  "$BRIDGE_URL/device/vibrate"

# Diálogo de três opções (aguarda escolha do usuário até 60s)
curl -sS -X POST -H "Authorization: Bearer $BRIDGE_TOKEN" \
  -H "Content-Type: application/json" \
  -d '{"title":"Próximo passo","message":"Como deseja continuar?","options":["Aplicar","Revisar","Cancelar"]}' \
  "$BRIDGE_URL/device/dialog"

# Compartilhar texto (Share Sheet)
curl -sS -X POST -H "Authorization: Bearer $BRIDGE_TOKEN" \
  -H "Content-Type: application/json" \
  -d '{"subject":"Resumo","text":"Relatório gerado com sucesso."}' \
  "$BRIDGE_URL/device/share"

# Abrir link externo (somente http:// ou https://)
curl -sS -X POST -H "Authorization: Bearer $BRIDGE_TOKEN" \
  -H "Content-Type: application/json" \
  -d '{"url":"https://developer.android.com"}' \
  "$BRIDGE_URL/device/open-link"

# Área de transferência (leitura recusa segredos e o token da ponte)
curl -sS -H "Authorization: Bearer $BRIDGE_TOKEN" "$BRIDGE_URL/device/clipboard"

curl -sS -X POST -H "Authorization: Bearer $BRIDGE_TOKEN" \
  -H "Content-Type: application/json" \
  -d '{"label":"OpenCode","text":"texto copiado"}' \
  "$BRIDGE_URL/device/clipboard"
```

## 5. Arquivos por Storage Access Framework (`/files/*`)

O acesso ocorre somente nas pastas autorizadas individualmente pelo usuário.
**Escrever e apagar sempre pausam a chamada e exigem confirmação explícita do usuário na tela ou notificação.**

```bash
# Listar aliases das pastas autorizadas
curl -sS -H "Authorization: Bearer $BRIDGE_TOKEN" "$BRIDGE_URL/files/folders"

# Listar arquivos em uma pasta autorizada
curl -sS -H "Authorization: Bearer $BRIDGE_TOKEN" \
  "$BRIDGE_URL/files/list?folder=notas&path="

# Ler arquivo de texto UTF-8
curl -sS -H "Authorization: Bearer $BRIDGE_TOKEN" \
  "$BRIDGE_URL/files/read?folder=notas&path=resumo.md"

# Escrever arquivo (pede confirmação do usuário)
curl -sS -X POST -H "Authorization: Bearer $BRIDGE_TOKEN" \
  -H "Content-Type: application/json" \
  -d '{"folder":"notas","path":"resumo.md","content":"# Resumo\nAtualizado.","mimeType":"text/markdown"}' \
  "$BRIDGE_URL/files/write"

# Apagar arquivo (pede confirmação do usuário)
curl -sS -X DELETE -H "Authorization: Bearer $BRIDGE_TOKEN" \
  -H "Content-Type: application/json" \
  -d '{"folder":"notas","path":"antigo.txt"}' \
  "$BRIDGE_URL/files/delete"
```

## 6. Sensores, localização e lanterna (`/hardware/*`)

Cada recurso possui permissão própria e vem desligado por padrão:

```bash
# Leitura instantânea de sensores (acelerômetro, giroscópio, luz, etc.)
curl -sS -H "Authorization: Bearer $BRIDGE_TOKEN" "$BRIDGE_URL/hardware/sensors"

# Localização atual ou última conhecida
curl -sS -H "Authorization: Bearer $BRIDGE_TOKEN" "$BRIDGE_URL/hardware/location"

# Ligar ou desligar lanterna
curl -sS -X POST -H "Authorization: Bearer $BRIDGE_TOKEN" \
  -H "Content-Type: application/json" \
  -d '{"enabled":true}' \
  "$BRIDGE_URL/hardware/torch"
```

## 7. Limites de segurança e auditoria

- **Somente loopback:** a ponte escuta exclusivamente em `127.0.0.1:3090`.
- **Recusas automáticas (HTTP 403):** a ponte recusa ler campos de senha, conteúdo sensível da área de transferência, o próprio token da sessão e qualquer pasta ou arquivo de credenciais (`.ssh`, `.aws`, `.gnupg`, `.env`, `credentials`, `credenciais`, `secrets`, `senhas`, `keystore`, `.pem`, `.key`, `.jks`, etc.).
- **Histórico completo:** toda ação que altera estado no aparelho (e toda tentativa bloqueada) é gravada no histórico visível no aplicativo.
- **Botão de emergência:** o usuário pode tocar em **Parar tudo** na notificação persistente ou no app para encerrar o servidor, cancelar confirmações pendentes e desligar a lanterna imediatamente.
