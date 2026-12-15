#Requires -Version 5.1
<#
.SYNOPSIS
    Report Windows hardware for sizing one headless Forge Commander simulation.
.DESCRIPTION
    Prints Windows host inventory and the selected Codex single-game reference.
    Measure the effective Linux allocation and game timing on the execution host.
.EXAMPLE
    .\Get-ForgeHardwareReport.ps1 | Set-Content -Encoding UTF8 .\forge-hardware.json
#>
[CmdletBinding()]
param()

if (-not (Get-Command Get-CimInstance -ErrorAction SilentlyContinue)) {
    throw 'Run this script in Windows PowerShell 5.1 or PowerShell 7 on Windows with CIM available.'
}

function Read-HardwareClass($ClassName, $Properties) {
    try {
        Get-CimInstance -ClassName $ClassName -Property $Properties -ErrorAction Stop
    } catch {
        Write-Warning "Windows could not read $ClassName. Its values will be unavailable."
    }
}

# Refuse partial totals, e.g. a multi-socket host with a missing core count.
function Get-PositiveTotal($Rows, $Property) {
    if (-not $Rows) { return $null }
    $total = 0L
    foreach ($row in $Rows) {
        $value = $row.$Property
        if ($null -eq $value -or $value -le 0) { return $null }
        $total += [long]$value
    }
    return $total
}

$processors = @(Read-HardwareClass Win32_Processor @('Name', 'NumberOfCores', 'NumberOfLogicalProcessors', 'MaxClockSpeed'))
$modules = @(Read-HardwareClass Win32_PhysicalMemory @('Capacity'))
$os = Read-HardwareClass Win32_OperatingSystem @('Caption', 'BuildNumber', 'OSArchitecture', 'TotalVisibleMemorySize', 'FreePhysicalMemory')

$cores = Get-PositiveTotal $processors NumberOfCores
$threads = Get-PositiveTotal $processors NumberOfLogicalProcessors
$installedBytes = Get-PositiveTotal $modules Capacity
$installedRamGiB = if ($null -ne $installedBytes) { [math]::Round($installedBytes / 1GB, 2) }
# The two OS memory counters are in KiB. Free RAM is a point-in-time observation.
$windowsUsableRamGiB = if ($os.TotalVisibleMemorySize -gt 0) { [math]::Round($os.TotalVisibleMemorySize / 1MB, 2) }
$windowsFreeRamGiB = if ($null -ne $os.FreePhysicalMemory) { [math]::Round($os.FreePhysicalMemory / 1MB, 2) }

$java = Get-Command java.exe -CommandType Application -ErrorAction SilentlyContinue | Select-Object -First 1
$javaVersion = if ($java) {
    # Java prints its version on stderr. Return only the version token to the report.
    & $java.Source -version 2>&1 | ForEach-Object {
        if ([string]$_ -match '^(?:java|openjdk) version "([0-9A-Za-z._+-]+)"') { $Matches[1] }
    } | Select-Object -First 1
}

[ordered]@{
    windows = [ordered]@{ edition = $os.Caption; build = $os.BuildNumber; architecture = $os.OSArchitecture }
    processors = @(
        foreach ($cpu in $processors) {
            [ordered]@{
                model = $cpu.Name
                physicalCores = $cpu.NumberOfCores
                logicalProcessors = $cpu.NumberOfLogicalProcessors
                reportedMaxMHz = $cpu.MaxClockSpeed
            }
        }
    )
    physicalCores = $cores
    logicalProcessors = $threads
    installedRamGiB = $installedRamGiB
    windowsUsableRamGiB = $windowsUsableRamGiB
    windowsFreeRamGiB = $windowsFreeRamGiB
    javaVersionOnPath = $javaVersion
    singleGameReference = [ordered]@{
        visibleLogicalProcessors = 3
        sustainedCpuQuota = 2
        environmentMemoryLimitGiB = 8
        concurrentGames = 1
    }
} | ConvertTo-Json -Depth 4
