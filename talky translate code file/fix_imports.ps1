$ErrorActionPreference = "Stop"
$base = "d:\project developing file\prototype 2\app\src\main\java\com\example\offlinevoiceassistant"

$importBlock = @"

import com.example.offlinevoiceassistant.audio.*
import com.example.offlinevoiceassistant.stt.*
import com.example.offlinevoiceassistant.translation.*
import com.example.offlinevoiceassistant.tts.*
import com.example.offlinevoiceassistant.pipeline.*
import com.example.offlinevoiceassistant.model.*

"@

$dirsToFix = @("audio", "stt", "translation", "tts", "pipeline", "model", "ui", "di")

foreach ($dir in $dirsToFix) {
    if (Test-Path "$base\$dir") {
        $files = Get-ChildItem -Path "$base\$dir" -Filter "*.kt" -Recurse
        foreach ($f in $files) {
            $content = Get-Content $f.FullName -Raw
            
            # If the file hasn't had the new imports appended underneath the package
            if (-not $content.Contains("import com.example.offlinevoiceassistant.stt.*")) {
                # Insert the block immediately after the package declaration
                $content = $content -replace '^(package .*(\r?\n))', "`$1$importBlock"
                Set-Content -Path $f.FullName -Value $content
            }
        }
    }
}
Write-Output "Imports forcibly added to all reorganized modules and ui layers."
