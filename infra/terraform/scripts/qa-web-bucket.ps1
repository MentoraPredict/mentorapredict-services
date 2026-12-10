<#
Creates the S3 bucket where mentorapredict-clients publishes the web of QA, as a static website with
public read of its files. A script and not Terraform: the laboratory denies reading the Object Lock
setting, which aws_s3_bucket needs. It can be run again.

Everything in the bucket is public: it only holds the build of the web, which carries no secrets.
Prints the values of 70-edge and of the publication of the web.
#>
param(
    # A name nobody else in AWS uses.
    [Parameter(Mandatory = $true)][string]$Bucket,
    [ValidateSet("us-east-1", "us-west-2")][string]$Region = "us-east-1"
)
. "$PSScriptRoot\qa-common.ps1"

$existing = aws s3api list-buckets --query "Buckets[?Name=='$Bucket'].Name" --output text
Assert-LastCommand "Listing buckets"
if (-not $existing) {
    if ($Region -eq "us-east-1") {
        aws s3api create-bucket --bucket $Bucket --region $Region | Out-Null
    } else {
        aws s3api create-bucket --bucket $Bucket --region $Region --create-bucket-configuration "LocationConstraint=$Region" | Out-Null
    }
    Assert-LastCommand "Creating the bucket"
}

# A new bucket refuses public policies: allow one, and keep public access lists blocked.
aws s3api put-public-access-block --bucket $Bucket --public-access-block-configuration `
    "BlockPublicAcls=true,IgnorePublicAcls=true,BlockPublicPolicy=false,RestrictPublicBuckets=false"
Assert-LastCommand "Allowing a public policy"

function Set-BucketJson([string]$Command, [string]$Option, [hashtable]$Document) {
    $file = [IO.Path]::GetTempFileName()
    try {
        [IO.File]::WriteAllText($file, ($Document | ConvertTo-Json -Depth 6 -Compress))
        aws s3api $Command --bucket $Bucket $Option "file://$file"
        Assert-LastCommand $Command
    } finally {
        Remove-Item $file
    }
}

Set-BucketJson "put-bucket-policy" "--policy" @{
    Version   = "2012-10-17"
    Statement = @(@{
        Sid       = "PublicReadOfTheWeb"
        Effect    = "Allow"
        Principal = "*"
        Action    = "s3:GetObject"
        Resource  = "arn:aws:s3:::$Bucket/*"
    })
}

# The error document is the application itself, so its addresses open when loaded directly.
Set-BucketJson "put-bucket-website" "--website-configuration" @{
    IndexDocument = @{ Suffix = "index.html" }
    ErrorDocument = @{ Key = "index.html" }
}

Write-Output ""
Write-Output "value of 70-edge:"
Write-Output ('  web_origin = "http://{0}.s3-website-{1}.amazonaws.com"' -f $Bucket, $Region)
Write-Output "publication of the web (mentorapredict-clients):"
Write-Output ('  WEB_BUCKET = "{0}"' -f $Bucket)
