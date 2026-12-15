param(
    [string]$Docx = (Join-Path $PSScriptRoot "..\..\corario.docx"),
    [string]$Out  = (Join-Path $PSScriptRoot "..\samples\corario.json"),
    # Revision del catalogo de fabrica: SUBELA cuando cambie el contenido, para que
    # los telefonos ya instalados reciban las canciones nuevas o corregidas.
    [int]$FactoryRevision = 1
)

# Convierte corario.docx al JSON que lee la app (CatalogFile: version + songs).
# Reglas:
#  - Cada parrafo con estilo "Ttulo1" (Titulo 1) inicia una cancion; su numero es
#    el orden de aparicion (001..160). El TOC de Word usa "TDC1" y se ignora.
#  - Los parrafos vacios separan estrofas.
#  - Las marcas //, /// y / de los bordes de linea y "Bis." se quitan: son ruido
#    de formato, no letra. La linea marcada con // (o mas) pertenece al coro;
#    el coro es el PRIMER grupo de lineas marcadas consecutivas. Las marcadas
#    que queden fuera pasan a las estrofas (la letra nunca se pierde).
#  - El titulo pasa a caso normal ("TE ALABARE" -> "Te Alabare").

Add-Type -AssemblyName System.IO.Compression.FileSystem
$ErrorActionPreference = "Stop"

$zip = [System.IO.Compression.ZipFile]::OpenRead($Docx)
try {
    $entry = $zip.Entries | Where-Object { $_.FullName -eq "word/document.xml" }
    $reader = New-Object System.IO.StreamReader($entry.Open(), [System.Text.Encoding]::UTF8)
    $xmlText = $reader.ReadToEnd()
    $reader.Close()
} finally {
    $zip.Dispose()
}

$doc = New-Object System.Xml.XmlDocument
$doc.LoadXml($xmlText)
$ns = New-Object System.Xml.XmlNamespaceManager($doc.NameTable)
$ns.AddNamespace("w", "http://schemas.openxmlformats.org/wordprocessingml/2006/main")

function Para-Style($p) {
    $s = $p.SelectSingleNode("w:pPr/w:pStyle/@w:val", $ns)
    if ($s) { return $s.Value }
    return "Normal"
}
function Para-Text($p) {
    return (($p.SelectNodes(".//w:t", $ns) | ForEach-Object { $_.InnerText }) -join "")
}
function Clean-Line($line) {
    $l = $line
    # quitar barras y variaciones al inicio
    $l = $l -replace '^\s*/+\s*', ''
    # quitar barras y variaciones al final (con o sin punto, con o sin espacios)
    $l = $l -replace '\s*/+\.?\s*$', ''
    # quitar "Bis." / "Bis" al final
    $l = $l -replace '\s*Bis\.?\s*$', ''
    # quitar (Bis) / (bis) al final
    $l = $l -replace '\s*\(Bis\)\s*$', ''
    $l = $l -replace '\s*\(bis\)\s*$', ''
    # quitar barras internas que quedan solas (ej: "Que bonito es/ cantar")
    $l = $l -replace '\s*/\s*', ' '
    # quitar /// o ///. al final
    $l = $l -replace '\s*/+\.?\s*$', ''
    return $l.Trim()
}
function To-TitleCase($s) {
    $words = $s -split ' '
    return (($words | ForEach-Object {
        if ($_ -eq '') { '' }
        else { ([string]$_[0]).ToUpperInvariant() + $_.Substring(1).ToLowerInvariant() }
    }) -join ' ')
}

# --- 1. Leer parrafos y partir canciones -------------------------------------------------
$raw = New-Object System.Collections.Generic.List[object]
$current = $null
foreach ($p in $doc.SelectNodes("//w:p", $ns)) {
    $style = Para-Style $p
    $text  = Para-Text $p
    if ($style -eq "Ttulo1") {
        if ($current) { $raw.Add($current) }
        $current = [pscustomobject]@{ Title = $text; Lines = [System.Collections.Generic.List[string]]::new() }
    }
    elseif ($current -ne $null -and ($style -eq "Normal")) {
        $current.Lines.Add($text)
    }
}
if ($current) { $raw.Add($current) }

# --- 2. Limpiar y repartir coro / estrofas ------------------------------------------------
$songs = New-Object System.Collections.Generic.List[object]
$totalLinesBefore = 0
foreach ($c in $raw) {
    $totalLinesBefore += ($c.Lines | Where-Object { $_.Trim() -ne "" }).Count

    $marked = $c.Lines | ForEach-Object { $_ -match "//" }
    $start = -1
    for ($i = 0; $i -lt $marked.Count; $i++) {
        if ($marked[$i]) { $start = $i; break }
    }
    $end = $start
    if ($start -ge 0) {
        while ($end + 1 -lt $marked.Count -and $marked[$end + 1]) { $end++ }
    }

    $chorus = $null
    if ($start -ge 0) {
        $chorus = [System.Collections.Generic.List[string]]::new()
        for ($i = $start; $i -le $end; $i++) {
            $clean = Clean-Line $c.Lines[$i]
            if ($clean -ne "") { $chorus.Add($clean) }
        }
        if ($chorus.Count -eq 0) { $chorus = $null }
    }

    $stanzas = New-Object System.Collections.Generic.List[object]
    $stanza = New-Object System.Collections.Generic.List[string]
    for ($i = 0; $i -lt $c.Lines.Count; $i++) {
        if ($i -ge $start -and $i -le $end) { continue }
        $clean = Clean-Line $c.Lines[$i]
        if ($clean -eq "") {
            if ($stanza.Count -gt 0) { $stanzas.Add($stanza.ToArray()); $stanza = [System.Collections.Generic.List[string]]::new() }
        } else {
            $stanza.Add($clean)
        }
    }
    if ($stanza.Count -gt 0) { $stanzas.Add($stanza.ToArray()) }

    $tt = [string]$c.Title
    $titleOut = To-TitleCase $tt.Trim()
    # Ojo: no usar `chorus = if (...) { $chorus.ToArray() }`; la expresión `if`
    # desenvuelve los arrays de un solo elemento y el coro acabaría siendo una
    # cadena, que kotlinx.serialization no puede leer como List<String>.
    $chorusOut = $null
    if ($chorus) { $chorusOut = $chorus.ToArray() }
    $songs.Add([pscustomobject]@{
        title = $titleOut
        stanzas = $stanzas.ToArray()
        chorus = $chorusOut
    })
}

# --- 3. Validaciones ----------------------------------------------------------------------
$problems = New-Object System.Collections.Generic.List[string]
if ($songs.Count -ne 160) { $problems.Add("se esperaban 160 canciones y hay $($songs.Count)") }
$dup = $songs.title | Group-Object | Where-Object { $_.Count -gt 1 }
if ($dup) { $problems.Add("titulos repetidos: $($dup.Name -join ', ')") }
foreach ($s in $songs) {
    if ($s.stanzas.Count -eq 0 -and -not $s.chorus) { $problems.Add("$($s.title): sin estrofas ni coro") }
    foreach ($st in $s.stanzas) { if ($st.Count -eq 0) { $problems.Add("$($s.title): estrofa vacía") } }
    if ($s.chorus -and $s.chorus.Count -eq 0) { $problems.Add("$($s.title): coro vacío") }
    $all = @($s.stanzas) + @($s.chorus)
    foreach ($line in $all) {
        if ($line -match "/" -or $line -match "Bis") { $problems.Add("$($s.title): línea con marca residual '$line'") }
    }
}
$totalLinesAfter = 0
foreach ($s in $songs) {
    $totalLinesAfter += ($s.stanzas | ForEach-Object { $_.Count } | Measure-Object -Sum).Sum
    if ($s.chorus) { $totalLinesAfter += $s.chorus.Count }
}
if ($totalLinesBefore -ne $totalLinesAfter) { $problems.Add("lineas antes=$totalLinesBefore despues=$totalLinesAfter (se perdio letra)") }
if ($problems.Count -gt 0) {
    Write-Output "VALIDACION FALLIDA:"
    foreach ($p in $problems) {
        if ($null -eq $p) { Write-Output "  - (null)" }
        else { Write-Output ("  - len={0} tipo={1} val=[{2}]" -f $p.Length, $p.GetType().FullName, $p) }
    }
    Write-Output ("muestra cancion 0: title=[{0}] stanzas={1} chorus={2}" -f $songs[0].title, $songs[0].stanzas.Count, $(if ($songs[0].chorus) { $songs[0].chorus.Count } else { "null" }))
    exit 1
}

# --- 4. Escribir JSON ---------------------------------------------------------------------
$idx = 0
$catalog = [pscustomobject]@{
    version = 1
    factoryRevision = $FactoryRevision
    songs = $songs | ForEach-Object {
        $idx++
        [pscustomobject]@{
            id            = "default-{0:D3}" -f $idx
            number        = "{0:D3}" -f $idx
            title         = $_.title
            stanzas       = $_.stanzas
            chorus        = $_.chorus
            isUserCreated = $false
        }
    }
}
$json = $catalog | ConvertTo-Json -Depth 8
[System.IO.File]::WriteAllText($Out, $json, (New-Object System.Text.UTF8Encoding $false))

Write-Output "OK: $($songs.Count) canciones, $totalLinesBefore lineas de letra, 0 problemas"
$withChorus = ($songs | Where-Object { $_.chorus }).Count
Write-Output "con coro: $withChorus, sin coro: $(($songs | Where-Object { -not $_.chorus }).Count)"
Write-Output "--- muestra 1 (con coro) ---"
$songs[0] | ConvertTo-Json -Depth 6
Write-Output "--- muestra 2 (sin coro) ---"
$songs[1] | ConvertTo-Json -Depth 6
$m3 = $songs | Where-Object { $_.title -eq "Tu amor por mi" }
Write-Output "--- muestra 3 (coro multiple en el docx) ---"
$m3 | ConvertTo-Json -Depth 6
