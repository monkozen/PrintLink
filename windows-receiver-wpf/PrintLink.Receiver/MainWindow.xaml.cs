using Microsoft.Win32;
using PrintLink.Receiver.Models;
using PrintLink.Receiver.Services;
using System;
using System.Collections.Generic;
using System.Collections.ObjectModel;
using System.Diagnostics;
using System.IO;
using System.Net;
using System.Net.Sockets;
using System.Windows;
using System.Windows.Media;
using System.Windows.Media.Animation;
using System.Windows.Threading;

namespace PrintLink.Receiver;

public partial class MainWindow : Window
{
    private readonly DispatcherTimer _clockTimer;
    private readonly ReceiverService _receiver = new();
    private readonly ObservableCollection<ReceivedFile> _receivedFiles = new();

    private int _verifiedCount;
    private int _failedCount;
    private long _totalVerifiedBytes;

    public MainWindow()
    {
        InitializeComponent();

        _clockTimer = new DispatcherTimer { Interval = TimeSpan.FromSeconds(1) };
        _clockTimer.Tick += (_, _) => UpdateClock();
        _clockTimer.Start();
        UpdateClock();

        _receiver.ProgressChanged += OnProgressChanged;
        _receiver.DocumentReceived += OnDocumentReceived;
        _receiver.TransferFailed += OnTransferFailed;
        _receiver.TransferRejected += OnTransferRejected;

        ReceivedFilesGrid.ItemsSource = _receivedFiles;

        LocalIpText.Text = FindLocalIpv4();

        string defaultFolder = Path.Combine(
            Environment.GetFolderPath(Environment.SpecialFolder.MyDocuments),
            "PrintLinkReceived");

        SetSaveFolder(defaultFolder);
        ApplyListeningState(false);
    }

    private void UpdateClock()
    {
        var now = DateTime.Now;
        ClockTimeText.Text = now.ToString("h:mm:ss tt");
        ClockDateText.Text = now.ToString("ddd, d MMM yyyy");
    }

    private void ToggleListeningButton_Click(object sender, RoutedEventArgs e)
    {
        if (_receiver.IsListening)
        {
            StopListening();
            return;
        }

        StartListening();
    }

    private void StartListening()
    {
        try
        {
            Directory.CreateDirectory(_receiver.SaveFolder);
            _receiver.Start();
        }
        catch (SocketException ex)
        {
            FooterStatusText.Text = "Could not start TCP or UDP listener";

            MessageBox.Show(
                this,
                $"Could not start PrintLink Receiver.\n\n" +
                $"Required ports: TCP {PrintLinkProtocol.Port} and " +
                $"UDP {DiscoveryProtocol.DiscoveryPort}.\n\n" +
                $"{ex.Message}\n\n" +
                "Check whether another program is using these ports.",
                "PrintLink Receiver - Connection Error",
                MessageBoxButton.OK,
                MessageBoxImage.Warning);
            return;
        }
        catch (Exception ex)
        {
            FooterStatusText.Text = "Could not start listening";
            MessageBox.Show(this, ex.Message, "PrintLink Receiver",
                MessageBoxButton.OK, MessageBoxImage.Warning);
            return;
        }

        ApplyListeningState(true);
        FooterStatusText.Text =     $"Listening · TCP {PrintLinkProtocol.Port} · Discovery UDP {DiscoveryProtocol.DiscoveryPort}";
    }

    private void StopListening()
    {
        _receiver.Stop();
        ApplyListeningState(false);
        ResetTransferPanel();
        FooterStatusText.Text = "Stopped · Transfer and discovery services closed";
    }

    private void ApplyListeningState(bool isListening)
    {
        var waveStoryboard = (Storyboard)FindResource("ListenerWaveStoryboard");

        if (isListening)
        {
            ListenerCard.BorderBrush = (Brush)FindResource("AccentBlueBrush");
            ListenerCard.BorderThickness = new Thickness(2);
            ListenerStatusPill.Background = (Brush)FindResource("SuccessTintBrush");
            ListenerStatusPill.BorderBrush = (Brush)FindResource("SuccessBorderBrush");
            ListenerStateText.Text = "Listening";
            ListenerStateText.Foreground = (Brush)FindResource("SuccessBrush");
            ListenerDot.Fill = (Brush)FindResource("SuccessBrush");
            ListenerPulseRing.Visibility = Visibility.Visible;
            waveStoryboard.Begin(this, true);
            ToggleListeningButton.Style = (Style)FindResource("DangerActionButton");
            ToggleLabelText.Text = "Stop Listening";
            ToggleIconText.Text = "\uE71A";
        }
        else
        {
            ListenerCard.BorderBrush = (Brush)FindResource("CardBorderBrush");
            ListenerCard.BorderThickness = new Thickness(1);
            ListenerStatusPill.Background = (Brush)FindResource("CardBackgroundBrush");
            ListenerStatusPill.BorderBrush = (Brush)FindResource("CardBorderBrush");
            ListenerStateText.Text = "Idle";
            ListenerStateText.Foreground = (Brush)FindResource("TextPrimaryBrush");
            waveStoryboard.Stop(this);
            ListenerPulseScale.ScaleX = 1;
            ListenerPulseScale.ScaleY = 1;
            ListenerPulseRing.Opacity = 0;
            ListenerPulseRing.Visibility = Visibility.Collapsed;
            ListenerDot.Fill = (Brush)FindResource("TextDimBrush");
            ToggleListeningButton.Style = (Style)FindResource("PrimaryActionButton");
            ToggleLabelText.Text = "Start Listening";
            ToggleIconText.Text = "\uE768";
        }

        BrowseButton.IsEnabled = !isListening;
    }

    private void CopyEndpointButton_Click(object sender, RoutedEventArgs e)
    {
        try
        {
            Clipboard.SetText($"{LocalIpText.Text}:{PortText.Text}");
            FooterStatusText.Text = "Copied IP and port to clipboard";
        }
        catch (Exception ex)
        {
            FooterStatusText.Text = $"Could not copy · {ex.Message}";
        }
    }

    private void BrowseButton_Click(object sender, RoutedEventArgs e)
    {
        if (_receiver.IsListening)
            return;

        var dialog = new OpenFolderDialog
        {
            Title = "Choose the folder where received documents are saved",
            InitialDirectory = Directory.Exists(_receiver.SaveFolder)
                ? _receiver.SaveFolder
                : Environment.GetFolderPath(Environment.SpecialFolder.MyDocuments)
        };

        if (dialog.ShowDialog(this) == true)
            SetSaveFolder(dialog.FolderName);
    }

    private void OpenFolderButton_Click(object sender, RoutedEventArgs e)
    {
        try
        {
            Directory.CreateDirectory(_receiver.SaveFolder);
            Process.Start(new ProcessStartInfo(_receiver.SaveFolder) { UseShellExecute = true });
        }
        catch (Exception ex)
        {
            FooterStatusText.Text = $"Could not open folder · {ex.Message}";
        }
    }

    private void OpenReceivedFileButton_Click(object sender, RoutedEventArgs e)
    {
        if (sender is not FrameworkElement { DataContext: ReceivedFile file })
            return;

        if (string.IsNullOrWhiteSpace(file.SavedPath) || !File.Exists(file.SavedPath))
        {
            FooterStatusText.Text = $"File not found · {file.FileName}";
            return;
        }

        try
        {
            Process.Start(new ProcessStartInfo(file.SavedPath) { UseShellExecute = true });
        }
        catch (Exception ex)
        {
            FooterStatusText.Text = $"Could not open {file.FileName} · {ex.Message}";
        }
    }

    private void SetSaveFolder(string folder)
    {
        _receiver.SaveFolder = folder;
        SavePathBox.Text = folder;
    }

    private void OnProgressChanged(object? sender, TransferProgressEventArgs e)
    {
        Dispatcher.BeginInvoke(() =>
        {
            TransferIdlePanel.Visibility = Visibility.Collapsed;
            TransferActivePanel.Visibility = Visibility.Visible;
            if (LivePill.Visibility != Visibility.Visible)
            {
                LivePill.Visibility = Visibility.Visible;
                ((Storyboard)FindResource("LivePillPulseStoryboard")).Begin(this, true);
            }

            TransferFileNameText.Text = e.FileName;
            TransferSenderText.Text = $"Android sender · {e.SenderLabel}";
            TransferPercentText.Text = $"{e.Percent}%";
            TransferBytesText.Text =
                $"{PrintLinkProtocol.FormatBytes(e.BytesReceived)} / {PrintLinkProtocol.FormatBytes(e.TotalBytes)}";

            TransferVerifyText.Text = "SHA-256 · Receiving...";
            TransferSpeedText.Text = $"{FormatSpeed(e.BytesPerSecond)} · about {RemainingSeconds(e)} sec left";

            UpdateProgressWidth(e.Percent);
        });
    }

    private void OnDocumentReceived(object? sender, DocumentReceivedEventArgs e)
    {
        Dispatcher.BeginInvoke(() =>
        {
            UpdateProgressWidth(100);

            TransferVerifyText.Text = "SHA-256 · Verified";
            TransferSpeedText.Text = $"Saved in {e.DurationSeconds:0.0} sec";

            _verifiedCount++;
            _totalVerifiedBytes += e.SizeBytes;
            VerifiedLegendText.Text = $"{_verifiedCount} verified";
            TotalBytesLegendText.Text = $"{PrintLinkProtocol.FormatBytes(_totalVerifiedBytes)} received";

            _receivedFiles.Insert(0, new ReceivedFile
            {
                FileName = e.FileName,
                ReceivedAt = e.ReceivedAt.ToString("h:mm:ss tt"),
                Size = PrintLinkProtocol.FormatBytes(e.SizeBytes),
                Status = "Verified",
                SavedPath = e.SavedPath
            });

            ReceivedCountText.Text = _receivedFiles.Count.ToString();

            FooterStatusText.Text = $"Saved {e.FileName} · SHA-256 {e.Sha256Hex[..12]}...";

            var timer = new DispatcherTimer { Interval = TimeSpan.FromSeconds(3) };
            timer.Tick += (_, _) =>
            {
                timer.Stop();
                ResetTransferPanel();
            };
            timer.Start();
        });
    }

    private void OnTransferRejected(object? sender, TransferFailedEventArgs e)
    {
        Dispatcher.BeginInvoke(() => { FooterStatusText.Text = $"Sender refused · {e.Message}"; });
    }

    private void OnTransferFailed(object? sender, TransferFailedEventArgs e)
    {
        Dispatcher.BeginInvoke(() =>
        {
            _failedCount++;
            FailedLegendText.Text = $"{_failedCount} failed";
            FooterStatusText.Text = $"Transfer failed · {e.Message}";

            ResetTransferPanel();
        });
    }

    private void ResetTransferPanel()
    {
        ((Storyboard)FindResource("LivePillPulseStoryboard")).Stop(this);
        TransferActivePanel.Visibility = Visibility.Collapsed;
        TransferIdlePanel.Visibility = Visibility.Visible;
        LivePill.Visibility = Visibility.Collapsed;
        UpdateProgressWidth(0);
    }

    private void UpdateProgressWidth(int percent)
    {
        double trackWidth = TransferProgressBar.Parent is FrameworkElement track
            ? track.ActualWidth - 2
            : 0;

        if (trackWidth <= 0)
        {
            TransferProgressBar.BeginAnimation(WidthProperty, null);
            TransferProgressBar.Width = 0;
            return;
        }

        double targetWidth = Math.Max(0, Math.Min(trackWidth, trackWidth * percent / 100.0));

        if (percent <= 0)
        {
            TransferProgressBar.BeginAnimation(WidthProperty, null);
            TransferProgressBar.Width = 0;
            return;
        }

        var animation = new DoubleAnimation
        {
            To = targetWidth,
            Duration = TimeSpan.FromMilliseconds(180),
            EasingFunction = new CubicEase { EasingMode = EasingMode.EaseOut }
        };
        TransferProgressBar.BeginAnimation(WidthProperty, animation);
    }

    private static string FormatSpeed(double bytesPerSecond)
    {
        if (bytesPerSecond >= 1_000_000)
            return $"{bytesPerSecond / 1_000_000.0:0.0} MB/s";

        if (bytesPerSecond >= 1_000)
            return $"{bytesPerSecond / 1_000.0:0} KB/s";

        return $"{bytesPerSecond:0} B/s";
    }

    private static int RemainingSeconds(TransferProgressEventArgs e)
    {
        if (e.BytesPerSecond <= 0)
            return 0;

        long left = e.TotalBytes - e.BytesReceived;
        return (int)Math.Max(0, Math.Round(left / e.BytesPerSecond));
    }

    private static string FindLocalIpv4()
    {
        var addresses = new List<string>();

        foreach (var nic in System.Net.NetworkInformation.NetworkInterface.GetAllNetworkInterfaces())
        {
            if (nic.OperationalStatus != System.Net.NetworkInformation.OperationalStatus.Up)
                continue;

            if (nic.NetworkInterfaceType == System.Net.NetworkInformation.NetworkInterfaceType.Loopback)
                continue;

            foreach (var info in nic.GetIPProperties().UnicastAddresses)
            {
                if (info.Address.AddressFamily == AddressFamily.InterNetwork &&
                    !IPAddress.IsLoopback(info.Address))
                {
                    addresses.Add(info.Address.ToString());
                }
            }
        }

        return addresses.Count > 0 ? addresses[0] : "Not connected";
    }

    protected override void OnClosed(EventArgs e)
    {
        _clockTimer.Stop();
        _receiver.Dispose();
        base.OnClosed(e);
    }
}
