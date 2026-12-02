$ErrorActionPreference = "Stop"
$base = "d:\project developing file\prototype 2\app\src\main\java\com\example\offlinevoiceassistant"

$dirs = @("audio", "stt", "translation", "tts", "pipeline", "model", "ui", "data", "di", "test")

foreach ($dir in $dirs) {
    if (Test-Path "$base\$dir") {
        $files = Get-ChildItem -Path "$base\$dir" -Filter "*.kt" -Recurse
        foreach ($f in $files) {
            $content = Get-Content $f.FullName -Raw
            
            # 1. Remove domain wildcard and explicit imports
            $content = $content -replace '(?m)^import com\.example\.offlinevoiceassistant\.domain\..*(\r?\n)?', ""
            
            # 2. Add the comprehensive module imports to all files (especially tests)
            $importBlock = @"

import com.example.offlinevoiceassistant.audio.*
import com.example.offlinevoiceassistant.stt.*
import com.example.offlinevoiceassistant.translation.*
import com.example.offlinevoiceassistant.tts.*
import com.example.offlinevoiceassistant.pipeline.*
import com.example.offlinevoiceassistant.model.*
import com.example.offlinevoiceassistant.data.*

"@
            if ($content -notmatch 'import com\.example\.offlinevoiceassistant\.audio\.\*') {
                $content = $content -replace '(?m)^(package .*(\r?\n))', "`$1$importBlock"
            }

            # 3. Specifically for TranslationBackendImpl, add data.SessionRepository explicitly just in case wildcard fails
            if ($f.Name -eq "TranslationBackendImpl.kt") {
                if ($content -notmatch 'import com\.example\.offlinevoiceassistant\.data\.SessionRepository') {
                    $content = $content -replace '(?m)^(package .*(\r?\n))', "`$1import com.example.offlinevoiceassistant.data.SessionRepository`r`n"
                }
            }
            
            # 4. Remove redundant self-wildcard imports
            $pkgMatch = [regex]::Match($content, '^package ([\w\.]+)')
            if ($pkgMatch.Success) {
                $pkg = $pkgMatch.Groups[1].Value
                $redundantImport = "import $pkg.*"
                $content = $content.Replace($redundantImport + "`r`n", "")
                $content = $content.Replace($redundantImport + "`n", "")
            }

            Set-Content -Path $f.FullName -Value $content
        }
    }
}

Write-Output "Comprehensive import fix applied to all modules including test."
