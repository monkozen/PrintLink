
using System;
using System.Linq;
using System.Text;

namespace PrintLink.Receiver.Services;

public static class DiscoveryProtocol
{
    public const int DiscoveryPort = 5051;

    public const string RequestMagic = "PLK_DISCOVER_V1";
    public const string ResponseMagic = "PLK_RECEIVER_V1";

    public const int MaxPacketSize = 1024;

    public static bool TryParseRequest(
        byte[] data,
        out string nonce)
    {
        nonce = string.Empty;

        if (data.Length == 0 ||
            data.Length > MaxPacketSize)
        {
            return false;
        }

        string message = Encoding.UTF8.GetString(data);

        string[] parts = message.Split('|');

        if (parts.Length != 2)
            return false;

        if (parts[0] != RequestMagic)
            return false;

        if (!Guid.TryParseExact(parts[1], "D", out _))
            return false;

        nonce = parts[1];

        return true;
    }

    public static string GetReceiverName()
    {
        string name = Environment.MachineName.Trim();

        if (string.IsNullOrWhiteSpace(name) ||
            name.Length > 100 ||
            name.Contains('|') ||
            name.Any(char.IsControl))
        {
            return "PrintLink Receiver";
        }

        return name;
    }

    public static byte[] CreateResponse(string nonce)
    {
        string receiverName = GetReceiverName();

        string response =
            $"{ResponseMagic}|{nonce}|{receiverName}|{PrintLinkProtocol.Port}";

        return Encoding.UTF8.GetBytes(response);
    }
}
