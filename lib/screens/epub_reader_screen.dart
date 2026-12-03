import 'dart:io';
import 'package:epub_pro/epub_pro.dart';
import 'package:material_ui/material_ui.dart';
import '../database/db_helper.dart';
import '../main.dart' show AppColors;
import '../models/book_model.dart';
import '../widgets/translation_bottom_sheet.dart';

enum _ReadingTheme { dark, sepia, light }

class _ChapterEntry {
  final String title;
  final String plainText;
  const _ChapterEntry({required this.title, required this.plainText});
}

class EpubReaderScreen extends StatefulWidget {
  final Book book;
  const EpubReaderScreen({super.key, required this.book});

  @override
  State<EpubReaderScreen> createState() => _EpubReaderScreenState();
}

class _EpubReaderScreenState extends State<EpubReaderScreen>
    with WidgetsBindingObserver {
  bool _showControls = true;
  bool _isLoading = true;
  String? _loadError;

  List<_ChapterEntry> _chapters = [];
  int _currentChapter = 1;
  double _fontSize = 16.0;
  _ReadingTheme _theme = _ReadingTheme.dark;

  DateTime _sessionStart = DateTime.now();
  final _scrollController = ScrollController();

  Color get _bgColor {
    switch (_theme) {
      case _ReadingTheme.sepia:
        return const Color(0xFFF5EDDC);
      case _ReadingTheme.light:
        return const Color(0xFFF8F8F8);
      case _ReadingTheme.dark:
        return Colors.black;
    }
  }

  Color get _textColor {
    switch (_theme) {
      case _ReadingTheme.sepia:
        return const Color(0xFF3B2F1E);
      case _ReadingTheme.light:
        return const Color(0xFF1A1A1A);
      case _ReadingTheme.dark:
        return const Color(0xFFE8E4D9);
    }
  }

  Color get _overlayColor {
    switch (_theme) {
      case _ReadingTheme.light:
        return Colors.white.withValues(alpha: 0.9);
      case _ReadingTheme.sepia:
        return const Color(0xFFF5EDDC).withValues(alpha: 0.92);
      case _ReadingTheme.dark:
        return Colors.black.withValues(alpha: 0.88);
    }
  }

  Color get _iconColor {
    switch (_theme) {
      case _ReadingTheme.light:
        return Colors.black87;
      case _ReadingTheme.sepia:
        return const Color(0xFF3B2F1E);
      case _ReadingTheme.dark:
        return Colors.white;
    }
  }

  IconData get _themeIcon {
    switch (_theme) {
      case _ReadingTheme.dark:
        return Icons.dark_mode_rounded;
      case _ReadingTheme.sepia:
        return Icons.wb_sunny_rounded;
      case _ReadingTheme.light:
        return Icons.light_mode_rounded;
    }
  }

  void _cycleTheme() {
    setState(() {
      _theme =
          _ReadingTheme.values[(_theme.index + 1) % _ReadingTheme.values.length];
    });
  }

  @override
  void initState() {
    super.initState();
    WidgetsBinding.instance.addObserver(this);
    _sessionStart = DateTime.now();
    _initEpub();
  }

  @override
  void dispose() {
    _scrollController.dispose();
    _recordReadingTime();
    WidgetsBinding.instance.removeObserver(this);
    _saveProgress();
    super.dispose();
  }

  @override
  void didChangeAppLifecycleState(AppLifecycleState state) {
    if (state == AppLifecycleState.paused ||
        state == AppLifecycleState.inactive) {
      _recordReadingTime();
    } else if (state == AppLifecycleState.resumed) {
      _sessionStart = DateTime.now();
    }
  }

  void _recordReadingTime() {
    final now = DateTime.now();
    final seconds = now.difference(_sessionStart).inSeconds;
    if (seconds > 0) {
      DBHelper.instance.addReadingTime(seconds);
    }
    _sessionStart = now;
  }

  String _htmlToPlainText(String html) {
    return html
        .replaceAll(RegExp(r'<br\s*/?>', caseSensitive: false), '\n')
        .replaceAll(
            RegExp(r'</(p|div|h[1-6]|li|blockquote)>', caseSensitive: false),
            '\n\n')
        .replaceAll(RegExp(r'<[^>]*>'), '')
        .replaceAll('&nbsp;', ' ')
        .replaceAll('&amp;', '&')
        .replaceAll('&lt;', '<')
        .replaceAll('&gt;', '>')
        .replaceAll('&quot;', '"')
        .replaceAll('&#39;', "'")
        .replaceAll(RegExp(r'\n{3,}'), '\n\n')
        .trim();
  }

  void _collectChapters(List<EpubChapter> chapters, List<_ChapterEntry> out) {
    for (final ch in chapters) {
      final text = _htmlToPlainText(ch.htmlContent ?? '');
      if (text.isNotEmpty) {
        final title = (ch.title?.trim().isNotEmpty ?? false)
            ? ch.title!.trim()
            : 'Chapter ${out.length + 1}';
        out.add(_ChapterEntry(title: title, plainText: text));
      }
      if (ch.subChapters.isNotEmpty) {
        _collectChapters(ch.subChapters, out);
      }
    }
  }

  Future<void> _initEpub() async {
    try {
      final file = File(widget.book.filePath);
      final bytes = await file.readAsBytes();
      final epubBook = await EpubReader.readBook(bytes);
      final collected = <_ChapterEntry>[];
      _collectChapters(epubBook.chapters, collected);

      if (!mounted) return;
      final savedPage = widget.book.currentPage;
      setState(() {
        _chapters = collected;
        if (collected.isNotEmpty) {
          _currentChapter = savedPage > 0
              ? savedPage.clamp(1, collected.length)
              : 1;
        }
        _isLoading = false;
      });
    } catch (e) {
      if (!mounted) return;
      setState(() {
        _loadError = e.toString();
        _isLoading = false;
      });
    }
  }

  void _goToChapter(int chapterNumber) {
    if (_chapters.isEmpty) return;
    final target = chapterNumber.clamp(1, _chapters.length);
    if (target == _currentChapter) return;
    setState(() => _currentChapter = target);
    if (_scrollController.hasClients) {
      _scrollController.jumpTo(0);
    }
    _saveProgress();
  }

  Future<void> _saveProgress() async {
    if (_chapters.isNotEmpty && widget.book.id != null) {
      await DBHelper.instance.updateReadingProgress(
        bookId: widget.book.id!,
        currentPage: _currentChapter,
        totalPages: _chapters.length,
      );
    }
  }

  Future<void> _saveAndNotify() async {
    _recordReadingTime();
    await _saveProgress();
    if (!mounted) return;
    ScaffoldMessenger.of(context).showSnackBar(
      SnackBar(
        content: const Text('Progress saved!'),
        backgroundColor: AppColors.green,
        behavior: SnackBarBehavior.floating,
        shape: RoundedRectangleBorder(borderRadius: BorderRadius.circular(12)),
        duration: const Duration(seconds: 1),
      ),
    );
  }

  void _showTableOfContents() {
    if (_chapters.isEmpty) return;
    showModalBottomSheet(
      context: context,
      isScrollControlled: true,
      backgroundColor: AppColors.surface2,
      shape: const RoundedRectangleBorder(
        borderRadius: BorderRadius.vertical(top: Radius.circular(24)),
      ),
      builder: (_) => DraggableScrollableSheet(
        initialChildSize: 0.6,
        maxChildSize: 0.9,
        minChildSize: 0.3,
        expand: false,
        builder: (_, scrollController) => Column(
          children: [
            Container(
              width: 36,
              height: 4,
              margin: const EdgeInsets.symmetric(vertical: 12),
              decoration: BoxDecoration(
                color: AppColors.borderBright,
                borderRadius: BorderRadius.circular(2),
              ),
            ),
            const Padding(
              padding: EdgeInsets.symmetric(horizontal: 16, vertical: 8),
              child: Align(
                alignment: Alignment.centerLeft,
                child: Text(
                  'Table of Contents',
                  style: TextStyle(
                    fontSize: 16,
                    fontWeight: FontWeight.bold,
                    color: AppColors.textPrimary,
                  ),
                ),
              ),
            ),
            const Divider(color: AppColors.border),
            Expanded(
              child: ListView.builder(
                controller: scrollController,
                itemCount: _chapters.length,
                itemBuilder: (_, i) {
                  final chNum = i + 1;
                  final selected = chNum == _currentChapter;
                  return ListTile(
                    title: Text(
                      _chapters[i].title,
                      style: TextStyle(
                        color: selected
                            ? AppColors.textPrimary
                            : AppColors.textSecondary,
                        fontWeight:
                            selected ? FontWeight.bold : FontWeight.normal,
                        fontSize: 14,
                      ),
                    ),
                    trailing: selected
                        ? const Icon(Icons.check_rounded,
                            color: AppColors.textPrimary, size: 18)
                        : null,
                    onTap: () {
                      Navigator.pop(context);
                      _goToChapter(chNum);
                    },
                  );
                },
              ),
            ),
          ],
        ),
      ),
    );
  }

  Widget _buildChapterContent() {
    final chapter = _chapters[_currentChapter - 1];
    return GestureDetector(
      onTap: () => setState(() => _showControls = !_showControls),
      child: SingleChildScrollView(
        controller: _scrollController,
        padding: const EdgeInsets.fromLTRB(22, 88, 22, 110),
        child: Column(
          crossAxisAlignment: CrossAxisAlignment.start,
          children: [
            Text(
              chapter.title,
              style: TextStyle(
                color: _textColor,
                fontSize: _fontSize + 4,
                fontWeight: FontWeight.bold,
              ),
            ),
            const SizedBox(height: 18),
            SelectableText(
              chapter.plainText,
              style: TextStyle(
                color: _textColor,
                fontSize: _fontSize,
                height: 1.75,
                fontFamily: 'Georgia',
                letterSpacing: 0.2,
              ),
              contextMenuBuilder: (context, editableTextState) {
                final buttonItems = <ContextMenuButtonItem>[];
                for (final item in editableTextState.contextMenuButtonItems) {
                  if (item.type == ContextMenuButtonType.copy) {
                    buttonItems.add(item);
                    break;
                  }
                }
                buttonItems.add(ContextMenuButtonItem(
                  label: 'Translate to Tamil',
                  onPressed: () {
                    ContextMenuController.removeAny();
                    final text = editableTextState.textEditingValue.selection
                        .textInside(editableTextState.textEditingValue.text);
                    if (text.isNotEmpty) {
                      TranslationBottomSheet.show(context, text);
                    }
                  },
                ));
                return AdaptiveTextSelectionToolbar.buttonItems(
                  anchors: editableTextState.contextMenuAnchors,
                  buttonItems: buttonItems,
                );
              },
            ),
            const SizedBox(height: 32),
            Row(
              mainAxisAlignment: MainAxisAlignment.spaceBetween,
              children: [
                OutlinedButton.icon(
                  onPressed: _currentChapter > 1
                      ? () => _goToChapter(_currentChapter - 1)
                      : null,
                  icon: const Icon(Icons.chevron_left_rounded),
                  label: const Text('Prev'),
                ),
                OutlinedButton.icon(
                  onPressed: _currentChapter < _chapters.length
                      ? () => _goToChapter(_currentChapter + 1)
                      : null,
                  icon: const Icon(Icons.chevron_right_rounded),
                  label: const Text('Next'),
                ),
              ],
            ),
          ],
        ),
      ),
    );
  }

  @override
  Widget build(BuildContext context) {
    return Scaffold(
      backgroundColor: _bgColor,
      body: Stack(
        children: [
          if (_isLoading)
            const Center(
              child: CircularProgressIndicator(color: AppColors.primary),
            )
          else if (_loadError != null || _chapters.isEmpty)
            Center(
              child: Padding(
                padding: const EdgeInsets.all(24),
                child: Column(
                  mainAxisSize: MainAxisSize.min,
                  children: [
                    const Icon(Icons.broken_image_outlined,
                        size: 56, color: AppColors.red),
                    const SizedBox(height: 16),
                    Text(
                      _loadError ?? 'No readable chapters found in EPUB',
                      textAlign: TextAlign.center,
                      style: TextStyle(color: _textColor, fontSize: 15),
                    ),
                    const SizedBox(height: 20),
                    FilledButton.icon(
                      onPressed: () => Navigator.pop(context),
                      icon: const Icon(Icons.arrow_back_rounded),
                      label: const Text('Go Back'),
                    ),
                  ],
                ),
              ),
            )
          else
            _buildChapterContent(),

          AnimatedSlide(
            offset: _showControls ? Offset.zero : const Offset(0, -1),
            duration: const Duration(milliseconds: 220),
            curve: Curves.easeInOut,
            child: _buildTopBar(),
          ),

          if (_chapters.isNotEmpty)
            Positioned(
              bottom: 0,
              left: 0,
              right: 0,
              child: AnimatedSlide(
                offset: _showControls ? Offset.zero : const Offset(0, 1),
                duration: const Duration(milliseconds: 220),
                curve: Curves.easeInOut,
                child: _buildBottomBar(),
              ),
            ),
        ],
      ),
    );
  }

  Widget _buildTopBar() {
    return Container(
      decoration: BoxDecoration(
        gradient: LinearGradient(
          begin: Alignment.topCenter,
          end: Alignment.bottomCenter,
          colors: [_overlayColor, _bgColor.withValues(alpha: 0)],
          stops: const [0.65, 1.0],
        ),
      ),
      child: SafeArea(
        bottom: false,
        child: SizedBox(
          height: 56,
          child: Row(
            children: [
              IconButton(
                icon: Icon(Icons.arrow_back_ios_new_rounded,
                    color: _iconColor, size: 20),
                onPressed: () => Navigator.pop(context),
              ),
              Expanded(
                child: Column(
                  crossAxisAlignment: CrossAxisAlignment.start,
                  mainAxisAlignment: MainAxisAlignment.center,
                  children: [
                    Text(
                      widget.book.title,
                      style: TextStyle(
                        color: _iconColor,
                        fontSize: 13,
                        fontWeight: FontWeight.bold,
                      ),
                      overflow: TextOverflow.ellipsis,
                    ),
                    if (_chapters.isNotEmpty)
                      Text(
                        'Ch. $_currentChapter of ${_chapters.length}',
                        style: TextStyle(
                          color: _iconColor.withValues(alpha: 0.55),
                          fontSize: 10,
                        ),
                      ),
                  ],
                ),
              ),
              IconButton(
                icon: Icon(Icons.text_decrease_rounded,
                    color: _iconColor.withValues(alpha: 0.75), size: 18),
                onPressed: () =>
                    setState(() => _fontSize = (_fontSize - 1).clamp(12.0, 28.0)),
              ),
              IconButton(
                icon: Icon(Icons.text_increase_rounded,
                    color: _iconColor.withValues(alpha: 0.75), size: 18),
                onPressed: () =>
                    setState(() => _fontSize = (_fontSize + 1).clamp(12.0, 28.0)),
              ),
              IconButton(
                icon: Icon(_themeIcon,
                    color: _iconColor.withValues(alpha: 0.75), size: 18),
                onPressed: _cycleTheme,
              ),
              IconButton(
                icon: Icon(Icons.list_rounded,
                    color: _iconColor.withValues(alpha: 0.75), size: 20),
                onPressed: _showTableOfContents,
              ),
              IconButton(
                icon: Icon(Icons.bookmark_add_outlined,
                    color: _iconColor.withValues(alpha: 0.75), size: 20),
                onPressed: _saveAndNotify,
              ),
            ],
          ),
        ),
      ),
    );
  }

  Widget _buildBottomBar() {
    final progress =
        _chapters.isNotEmpty ? _currentChapter / _chapters.length : 0.0;
    return Container(
      decoration: BoxDecoration(
        gradient: LinearGradient(
          begin: Alignment.bottomCenter,
          end: Alignment.topCenter,
          colors: [_overlayColor, _bgColor.withValues(alpha: 0)],
          stops: const [0.6, 1.0],
        ),
      ),
      padding: const EdgeInsets.fromLTRB(20, 20, 20, 28),
      child: SafeArea(
        top: false,
        child: Column(
          mainAxisSize: MainAxisSize.min,
          children: [
            ClipRRect(
              borderRadius: BorderRadius.circular(4),
              child: Stack(
                children: [
                  Container(
                    height: 3,
                    color: _iconColor.withValues(alpha: 0.15),
                  ),
                  FractionallySizedBox(
                    widthFactor: progress,
                    child: Container(
                      height: 3,
                      decoration: BoxDecoration(
                        borderRadius: BorderRadius.circular(4),
                        gradient: const LinearGradient(
                          colors: [AppColors.primary, AppColors.accent],
                        ),
                      ),
                    ),
                  ),
                ],
              ),
            ),
            const SizedBox(height: 6),
            Text(
              '${(progress * 100).toInt()}% • Ch. $_currentChapter / ${_chapters.length}',
              style: TextStyle(
                color: _iconColor.withValues(alpha: 0.5),
                fontSize: 11,
              ),
            ),
          ],
        ),
      ),
    );
  }
}
