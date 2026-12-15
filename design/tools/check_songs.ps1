Add-Type -AssemblyName System.IO.Compression.FileSystem
$zip = [System.IO.Compression.ZipFile]::OpenRead((Join-Path $PSScriptRoot "..\..\corario.docx"))
$entry = $zip.Entries | Where-Object { $_.FullName -eq "word/document.xml" }
$reader = New-Object System.IO.StreamReader($entry.Open(), [System.Text.Encoding]::UTF8)
$xml = $reader.ReadToEnd(); $reader.Close(); $zip.Dispose()
$doc = New-Object System.Xml.XmlDocument; $doc.LoadXml($xml)
$ns = New-Object System.Xml.XmlNamespaceManager($doc.NameTable); $ns.AddNamespace("w", "http://schemas.openxmlformats.org/wordprocessingml/2006/main")
$paras = $doc.SelectNodes("//w:body/w:p", $ns)
function Para-Style($p) { $s = $p.SelectSingleNode("w:pPr/w:pStyle/@w:val", $ns); if ($s) { return $s.Value }; return "Normal" }
function Para-Text($p) { return ($p.SelectNodes(".//w:t", $ns) | ForEach-Object { $_.InnerText }) -join "" }
$cur = $null
for ($i = 0; $i -lt $paras.Count; $i++) {
    $p = $paras[$i]
    $style = Para-Style $p; $text = Para-Text $p
    if ($style -eq "Ttulo1") {
        if ($cur -and ($cur.Title -match "Am[oó]nanos" -or $cur.Title -match "Cristo Me Dijo")) {
            Write-Output "=== $($cur.Title) ==="
            $cur.Lines | ForEach-Object { Write-Output "  | $_" }
        }
        $cur = @{ Title = $text; Lines = [System.Collections.Generic.List[string]]::new() }
    } elseif ($cur -and ($style -eq "Normal")) { $cur.Lines.Add($text) }
}
if ($cur -and ($cur.Title -match "Am[oó]nanos" -or $cur.Title -match "Cristo Me Dijo")) { Write-Output "=== $($cur.Title) ==="; $cur.Lines | ForEach-Object { Write-Output "  | $_" } }