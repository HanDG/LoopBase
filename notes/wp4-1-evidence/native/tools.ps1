. (Join-Path $PSScriptRoot '../../wp6-1-evidence/native/tools.ps1')
$NativeEvidence=$PSScriptRoot
$NativeAudit=Join-Path $PSScriptRoot 'session.jsonl'
$NativeProjects=Get-Content (Join-Path $PSScriptRoot 'projects.json') -Raw|ConvertFrom-Json
$NativeProject=$NativeProjects.main
# DevTools RC's automator wait/getData channel times out after compile; its direct runtime/element channel works.
function Native-Data([string]$Field){
 if($Field -notmatch '^[A-Za-z_][A-Za-z0-9_]*(\.[A-Za-z_][A-Za-z0-9_]*)*$'){throw 'Read path is not a field path'}
 $r=Invoke-Native 'automation_evaluate' @('--fn-source',("function(){var p=getCurrentPages();return p.length?p[p.length-1].data."+$Field+":null;}"))
 return $r.result.result
}
function Native-Nav([string]$Route){
 $file=Join-Path $NativeEvidence 'navigate.json';[IO.File]::WriteAllText($file,(ConvertTo-Json -InputObject @(@{url=$Route}) -Compress),[Text.UTF8Encoding]::new($false))
 Invoke-Native 'automation_wx_api' @('--action','call','--method','reLaunch','--args-file',$file)|Out-Null
 $expected=$Route.Split('?')[0].TrimStart('/');for($n=0;$n -lt 8;$n++){$current=Invoke-Native 'automation_runtime_info' @('--action','currentPage');if($current.currentPage.path -eq $expected){return}}throw 'Navigation did not reach target page'
}
function Native-Tap([string]$Selector){Invoke-Native 'automation_element_action' @('--action','tap','--selector',$Selector.Replace('"',"'"))|Out-Null}
function Native-Input([string]$Selector,[string]$Value){Invoke-Native 'automation_element_action' @('--action','input','--selector',$Selector.Replace('"',"'"),'--value',$Value)|Out-Null}
function Native-State([string]$Expected){for($i=0;$i -lt 10;$i++){$state=Native-Data 'state';$busy=Native-Data 'busy';if($state -eq $Expected -and ($busy -isnot [bool] -or !$busy)){return}}throw "Expected $Expected, got $state / $(Native-Data 'errorMessage')"}
