using System;
using System.IO;

namespace PrintLink.Receiver.Models;

public class ReceivedFile
{
    public string FileName { get; set; } = string.Empty;

    public string ReceivedAt { get; set; } = string.Empty;

    public string Size { get; set; } = string.Empty;

    public string Status { get; set; } = string.Empty;

    public string SavedPath { get; set; } = string.Empty;

    public bool IsPdf => Path.GetExtension(FileName).Equals(".pdf", StringComparison.OrdinalIgnoreCase);

    public string FileTypeLabel => IsPdf ? "PDF" : "DOCX";

    public bool IsVerified => Status == "Verified";
}
