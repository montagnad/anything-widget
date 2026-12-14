<#
.SYNOPSIS
    Envia o widget.json para o celular Android e manda o widget recarregar.

.DESCRIPTION
    Requer: celular conectado via USB (ou adb connect ip:porta) com depuração ativa,
    app Anything Widget instalado e pelo menos um widget adicionado à tela inicial
    (para o diretório externo do app existir).

.EXAMPLE
    .\scripts\push-widget.ps1
    .\scripts\push-widget.ps1 -Serial 192.168.0.10:5555
    .\scripts\push-widget.ps1 -Config .\meu-widget.json

    # envia o bundle e vincula o widget 129 ao perfil "lancamento":
    .\scripts\push-widget.ps1 -WidgetId 129 -Profile lancamento

.NOTES
    No Linux/macOS use scripts/push-widget.sh com os mesmos recursos
    (--serial, --widget-id, --profile).
#>
param(
    [string]$Config = (Join-Path $PSScriptRoot '..\widget.json'),
    [string]$Package = 'com.montagnad.anythingwidget',
    [string]$Serial = '',
    [int]$WidgetId = -1,
    [string]$Profile = ''
)

if (($WidgetId -ge 0) -xor ($Profile -ne '')) {
    throw 'Use -WidgetId e -Profile juntos para vincular um widget a um perfil.'
}

# 'Continue' para que o stderr do adb (ex.: "1 file pushed") não vire exceção no
# Windows PowerShell 5.1; os erros são tratados explicitamente com throw/LASTEXITCODE.
$ErrorActionPreference = 'Continue'

$adbCommand = Get-Command adb -ErrorAction SilentlyContinue
if (-not $adbCommand) { throw 'adb não encontrado no PATH. Instale o Android platform-tools.' }
$adb = $adbCommand.Source

$configPath = $null
try {
    $configPath = (Resolve-Path -LiteralPath $Config -ErrorAction Stop).Path
    $raw = Get-Content -LiteralPath $configPath -Raw -Encoding UTF8 -ErrorAction Stop
    $null = $raw | ConvertFrom-Json -ErrorAction Stop
} catch {
    throw "Config inválida em $Config : $($_.Exception.Message)"
}

# Lista aparelhos prontos (estado "device"). Entradas mdns (_adb-tls-connect._tcp)
# costumam ser o mesmo aparelho visto por outro transporte, então têm prioridade menor.
$lines = @(& $adb devices 2>$null | Select-Object -Skip 1)
$ready = @()
foreach ($line in $lines) {
    $parts = @(($line -split '\s+') | Where-Object { $_ })
    if ($parts.Count -ge 2 -and $parts[1] -eq 'device') {
        $ready += [pscustomobject]@{ Serial = $parts[0]; IsMdns = ($parts[0] -like '*._adb-tls-connect._tcp') }
    }
}
$serials = @($ready | ForEach-Object { $_.Serial })

if ($Serial) {
    if ($serials -notcontains $Serial) {
        throw "Dispositivo '$Serial' não está pronto no adb. Veja 'adb devices'."
    }
    $target = $Serial
} else {
    $preferred = @($ready | Where-Object { -not $_.IsMdns } | ForEach-Object { $_.Serial })
    $candidates = @(if ($preferred.Count -gt 0) { $preferred } else { $serials })
    if ($candidates.Count -eq 0) {
        throw 'Nenhum celular autorizado encontrado via adb. Conecte o cabo (ou rode adb connect ip:porta) e aceite a depuração.'
    }
    if ($candidates.Count -gt 1) {
        throw "Mais de um celular conectado ($($candidates -join ', ')). Escolha um com -Serial."
    }
    $target = [string]$candidates[0]
}

$adbArgs = @('-s', $target)
$remote = "/sdcard/Android/data/$Package/files/config.json"
Write-Host "Enviando $configPath -> ${target}:$remote"
& $adb @adbArgs push $configPath $remote 2>&1 | ForEach-Object { Write-Host "$_" }
if ($LASTEXITCODE -ne 0) { throw 'adb push falhou.' }

if ($WidgetId -ge 0) {
    Write-Host "Vinculando o widget id $WidgetId ao perfil '$Profile' e recarregando..."
    $broadcastArgs = @('-s', $target, 'shell', 'am', 'broadcast', '-n', "$Package/.widget.RefreshReceiver", '-a', "$Package.ACTION_REFRESH", '--ei', 'widget_id', "$WidgetId", '--es', 'profile', $Profile)
    & $adb @broadcastArgs 2>&1 | ForEach-Object { Write-Host "$_" }
} else {
    Write-Host 'Pedindo ao widget para recarregar...'
    & $adb @adbArgs shell am broadcast -n "$Package/.widget.RefreshReceiver" -a "$Package.ACTION_REFRESH" 2>&1 | ForEach-Object { Write-Host "$_" }
}
if ($LASTEXITCODE -ne 0) { throw 'adb shell am broadcast falhou. O app está instalado no celular?' }

Write-Host 'Pronto. Veja o widget na tela inicial (ou toque no botão de atualizar dele).'
