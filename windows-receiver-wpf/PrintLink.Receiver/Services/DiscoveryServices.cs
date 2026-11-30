
using System;
using System.Diagnostics;
using System.Net;
using System.Net.Sockets;
using System.Threading;
using System.Threading.Tasks;

namespace PrintLink.Receiver.Services;

public sealed class DiscoveryService : IDisposable
{
    private readonly UdpClient _udp;

    public DiscoveryService()
    {
        _udp = new UdpClient(
            new IPEndPoint(
                IPAddress.Any,
                DiscoveryProtocol.DiscoveryPort
            )
        );
    }

    public async Task RunAsync(CancellationToken token)
    {
        while (!token.IsCancellationRequested)
        {
            try
            {
                UdpReceiveResult request =
                    await _udp.ReceiveAsync(token)
                        .ConfigureAwait(false);

                if (!DiscoveryProtocol.TryParseRequest(
                        request.Buffer,
                        out string nonce))
                {
                    continue;
                }

                byte[] response =
                    DiscoveryProtocol.CreateResponse(nonce);

                await _udp.SendAsync(
                    response.AsMemory(),
                    request.RemoteEndPoint,
                    token
                ).ConfigureAwait(false);

                Debug.WriteLine(
                    $"PrintLink discovery response sent to " +
                    $"{request.RemoteEndPoint}"
                );
            }
            catch (OperationCanceledException)
                when (token.IsCancellationRequested)
            {
                return;
            }
            catch (ObjectDisposedException)
            {
                return;
            }
            catch (SocketException ex)
            {
                if (token.IsCancellationRequested)
                    return;

                Debug.WriteLine(
                    $"Discovery socket error: {ex.Message}"
                );

                try
                {
                    await Task.Delay(100, token)
                        .ConfigureAwait(false);
                }
                catch (OperationCanceledException)
                {
                    return;
                }
            }
        }
    }

    public void Dispose()
    {
        _udp.Dispose();
    }
}
