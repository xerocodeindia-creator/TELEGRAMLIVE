package com.aisha.team;

/** Written by team-app/tools/looks.py. Name, hue, colour and light of the surfaces, page top and bottom, first animation, six matching colours. */
final class Looks {
    static final String[] NAME = { "Midnight", "Pure Black", "Ocean", "Forest", "Royal", "Rose", "Ruby", "Sunset", "Gold", "Coffee", "Emerald", "Arctic", "Neon", "Galaxy", "Graphite" };
    static final float[][] SURFACE = { { 222f, 1f, 1f }, { 220f, 0f, 0.75f }, { 198f, 1.05f, 1.1f }, { 150f, 0.85f, 1.05f }, { 268f, 1.05f, 1.1f }, { 336f, 0.9f, 1.05f }, { 354f, 0.95f, 1f }, { 18f, 0.95f, 1.05f }, { 42f, 0.7f, 1f }, { 27f, 0.6f, 1.15f }, { 172f, 0.95f, 1.05f }, { 205f, 0.65f, 1.6f }, { 288f, 1f, 1f }, { 246f, 1.05f, 1.1f }, { 220f, 0.25f, 1.7f } };
    static final int[][] PAGE = { { 0xFF060912, 0xFF060912 }, { 0xFF000000, 0xFF000000 }, { 0xFF03202E, 0xFF020A12 }, { 0xFF05211A, 0xFF030C09 }, { 0xFF1B0B36, 0xFF090414 }, { 0xFF2B0A1C, 0xFF0E040A }, { 0xFF2A070C, 0xFF0D0305 }, { 0xFF31130A, 0xFF0F0604 }, { 0xFF241A06, 0xFF0B0803 }, { 0xFF1F1510, 0xFF0C0806 }, { 0xFF04241F, 0xFF020D0B }, { 0xFF16242F, 0xFF0A1118 }, { 0xFF1D0628, 0xFF07020C }, { 0xFF120F35, 0xFF050412 }, { 0xFF1A1C21, 0xFF0D0E11 } };
    static final int[] MOVE = { 0, 0, 4, 5, 1, 9, 0, 6, 10, 0, 7, 2, 11, 8, 3 };
    static final int[][] COLOR = { { 0xFF2F6BFF, 0xFF7C5CFF, 0xFF0EA5C6, 0xFF12A56B, 0xFFF0762E, 0xFFEC4899 },
        { 0xFF8E99AB, 0xFF2F6BFF, 0xFFD9A21B, 0xFF16A765, 0xFFE5484D, 0xFFA855F7 },
        { 0xFF0EA5E9, 0xFF06B6D4, 0xFF14B8A6, 0xFF3B82F6, 0xFF6366F1, 0xFFF59E0B },
        { 0xFF10B981, 0xFF65A30D, 0xFF0D9488, 0xFFCA8A04, 0xFF22C55E, 0xFFEA7A2B },
        { 0xFF8B5CF6, 0xFFA855F7, 0xFF6366F1, 0xFFEC4899, 0xFFD9A21B, 0xFF06B6D4 },
        { 0xFFEC4899, 0xFFF43F5E, 0xFFD946EF, 0xFFF97362, 0xFFA855F7, 0xFFD9A21B },
        { 0xFFE5484D, 0xFFF0562E, 0xFFDB2777, 0xFFD9A21B, 0xFF8E99AB, 0xFFF97316 },
        { 0xFFF97316, 0xFFF43F5E, 0xFFF59E0B, 0xFFEC4899, 0xFFD946EF, 0xFFEAB308 },
        { 0xFFD9A21B, 0xFFB8860B, 0xFFF59E0B, 0xFFC27B3E, 0xFF8E99AB, 0xFF16A765 },
        { 0xFFC27B3E, 0xFFA16207, 0xFFD97745, 0xFF7C9A3D, 0xFF0D9488, 0xFFE5484D },
        { 0xFF14B8A6, 0xFF10B981, 0xFF06B6D4, 0xFF0EA5E9, 0xFF84A514, 0xFFF59E0B },
        { 0xFF38A9DB, 0xFF5B8DEF, 0xFF14B8A6, 0xFF8E99AB, 0xFF7C5CFF, 0xFFF472A0 },
        { 0xFFD946EF, 0xFFEC4899, 0xFF06B6D4, 0xFF22C55E, 0xFF8B5CF6, 0xFFF0562E },
        { 0xFF6366F1, 0xFF8B5CF6, 0xFF3B82F6, 0xFFD946EF, 0xFF0EA5E9, 0xFFF59E0B },
        { 0xFF5B8DEF, 0xFF8E99AB, 0xFF14B8A6, 0xFFF0762E, 0xFFE5484D, 0xFFA855F7 } };
}
