$ErrorActionPreference = "Stop"
$base = "d:\project developing file\prototype 2\app\src\main\java\com\example\offlinevoiceassistant"
$domain = "$base\domain"

$map = @{
    "AudioCaptureManager.kt"         = "audio"
    "VoiceActivityDetector.kt"       = "audio"
    "MicAudioSource.kt"              = "audio"
  
    "WhisperEngine.kt"               = "stt"
    "StreamingSpeechRecognizer.kt"   = "stt"
  
    "MLKitTranslator.kt"             = "translation"
    "TranslatorEngine.kt"            = "translation"
  
    "TTSManager.kt"                  = "tts"
    "SpeechOutputManager.kt"         = "tts"
  
    "LiveTranslationPipeline.kt"     = "pipeline"
    "RealtimeTranslationPipeline.kt" = "pipeline"
    "TranslationBackend.kt"          = "pipeline"
    "TranslationBackendImpl.kt"      = "pipeline"
    "SentenceBuffer.kt"              = "pipeline"
    "TranslationService.kt"          = "pipeline"
  
    "ModelManager.kt"                = "model"
    "WhisperModelManager.kt"         = "model"
    "TranslationTestManager.kt"      = "pipeline"
    "models\LanguageModel.kt"        = "model"
}

# Ensure directories exist
$map.Values | Select-Object -Unique | ForEach-Object {
    $dir = "$base\$_"
    if (-not (Test-Path $dir)) {
        New-Item -ItemType Directory -Force -Path $dir | Out-Null
    }
}

# Copy models folder contents into model
if (Test-Path "$domain\models") {
    $modelsDir = Get-ChildItem -Path "$domain\models" -Filter "*.kt"
    foreach ($mFile in $modelsDir) {
        $destFile = "$base\model\" + $mFile.Name
        Move-Item -Path $mFile.FullName -Destination $destFile -Force
        $content = Get-Content $destFile -Raw
        $content = $content -replace 'package com\.example\.offlinevoiceassistant\.domain\.models', "package com.example.offlinevoiceassistant.model"
        Set-Content -Path $destFile -Value $content
        
        # We need to find references to com.example.offlinevoiceassistant.domain.models and change to com.example.offlinevoiceassistant.model
    }
}

# Move files and update packages
foreach ($key in $map.Keys) {
    if ($key.Contains("\")) { continue } # handled above
    
    $folder = $map[$key]
    $srcPath = "$domain\$key"
    $destPath = "$base\$folder\$key"
    
    if (Test-Path $srcPath) {
        Move-Item -Path $srcPath -Destination $destPath -Force
        
        $content = Get-Content $destPath -Raw
        $content = $content -replace 'package com\.example\.offlinevoiceassistant\.domain', "package com.example.offlinevoiceassistant.$folder"
        Set-Content -Path $destPath -Value $content
    }
}

# Project-wide import updates
$allKt = Get-ChildItem -Path $base -Recurse -Filter "*.kt"
foreach ($f in $allKt) {
    $content = Get-Content $f.FullName -Raw
    $modified = $false
    
    # Update wildcard domain imports
    if ($content -match "import com\.example\.offlinevoiceassistant\.domain\.\*") {
        $newImports = "import com.example.offlinevoiceassistant.audio.*`r`nimport com.example.offlinevoiceassistant.stt.*`r`nimport com.example.offlinevoiceassistant.translation.*`r`nimport com.example.offlinevoiceassistant.tts.*`r`nimport com.example.offlinevoiceassistant.pipeline.*`r`nimport com.example.offlinevoiceassistant.model.*`r`nimport com.example.offlinevoiceassistant.domain.*"
        $content = $content -replace 'import com\.example\.offlinevoiceassistant\.domain\.\*', $newImports
        $modified = $true
    }
    
    # Specifically update the LanguageModel import which was in models
    if ($content -match "import com\.example\.offlinevoiceassistant\.domain\.models\.LanguageModel") {
        $content = $content -replace "import com\.example\.offlinevoiceassistant\.domain\.models\.LanguageModel", "import com.example.offlinevoiceassistant.model.LanguageModel"
        $modified = $true
    }
    
    # Specific class imports that might have been explicitly imported
    foreach ($key in $map.Keys) {
        if ($key.Contains("\")) { continue }
        $className = $key.Replace(".kt", "")
        $folder = $map[$key]
        $oldImport = "import com.example.offlinevoiceassistant.domain.$className"
        $newImport = "import com.example.offlinevoiceassistant.$folder.$className"
        
        if ($content.Contains($oldImport)) {
            $content = $content.Replace($oldImport, $newImport)
            $modified = $true
        }
    }
    
    if ($modified) {
        Set-Content -Path $f.FullName -Value $content
    }
}
Write-Output "Refactoring complete."
