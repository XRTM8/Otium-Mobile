//! Native Android FFI bridge for Otium Reader.
//! Dedicated to high-speed Arabic text root normalization & in-page search.

uniffi::setup_scaffolding!();

#[derive(uniffi::Record)]
pub struct ArabicMatchRecord {
    pub start_offset: u32,
    pub end_offset: u32,
}

#[uniffi::export]
pub fn bridge_arabic_stem(word: String) -> String {
    otium_core::search::arabic_light_stem(&word).to_string()
}

fn find_utf8_matches(text: &str, trimmed: &str) -> Vec<otium_core::search::SearchMatch> {
    let stemmed = otium_core::search::find_arabic_stemmed_matches(text, trimmed);
    if !stemmed.is_empty() {
        return stemmed;
    }
    let exact = otium_core::search::find_arabic_matches(text, trimmed);
    if !exact.is_empty() || trimmed.chars().any(char::is_whitespace) {
        exact
    } else {
        otium_core::search::find_arabic_fuzzy_matches(text, trimmed, 1)
    }
}

#[uniffi::export]
pub fn bridge_find_arabic_matches(text: String, query: String) -> Vec<ArabicMatchRecord> {
    let trimmed = query.trim();
    if trimmed.is_empty() || text.is_empty() {
        return Vec::new();
    }

    let mut utf8_matches = find_utf8_matches(&text, trimmed);

    if utf8_matches.is_empty() {
        return Vec::new();
    }

    utf8_matches.sort_unstable_by_key(|m| (m.start_offset, m.end_offset));

    let mut utf16_pos = 0u32;
    let mut char_iter = text.char_indices().peekable();
    let mut advance_to = |target_byte: usize| -> u32 {
        while let Some(&(b_idx, ch)) = char_iter.peek() {
            if b_idx >= target_byte {
                break;
            }
            char_iter.next();
            utf16_pos += ch.len_utf16() as u32;
        }
        utf16_pos
    };

    utf8_matches
        .into_iter()
        .map(|m| ArabicMatchRecord {
            start_offset: advance_to(m.start_offset),
            end_offset: advance_to(m.end_offset),
        })
        .collect()
}

use std::ffi::{CStr, CString};
use std::os::raw::c_char;

#[no_mangle]
pub extern "C" fn otium_count_arabic_matches(text_ptr: *const c_char, query_ptr: *const c_char) -> i32 {
    std::panic::catch_unwind(|| {
        if text_ptr.is_null() || query_ptr.is_null() {
            return 0;
        }
        let text = unsafe { CStr::from_ptr(text_ptr) }.to_string_lossy();
        let query = unsafe { CStr::from_ptr(query_ptr) }.to_string_lossy();
        let trimmed = query.trim();
        if trimmed.is_empty() || text.is_empty() {
            return 0;
        }
        let count = find_utf8_matches(&text, trimmed).len();
        count.min(i32::MAX as usize) as i32
    })
    .unwrap_or(0)
}

#[no_mangle]
pub extern "C" fn otium_find_arabic_matches_json(
    text_ptr: *const c_char,
    query_ptr: *const c_char,
) -> *mut c_char {
    std::panic::catch_unwind(|| {
        if text_ptr.is_null() || query_ptr.is_null() {
            return CString::new("[]").unwrap().into_raw();
        }
        let text = unsafe { CStr::from_ptr(text_ptr) }.to_string_lossy().into_owned();
        let query = unsafe { CStr::from_ptr(query_ptr) }.to_string_lossy().into_owned();
        let matches = bridge_find_arabic_matches(text, query);
        let mut json = String::with_capacity(matches.len() * 14 + 2);
        json.push('[');
        for (i, m) in matches.iter().enumerate() {
            if i > 0 {
                json.push(',');
            }
            json.push('[');
            json.push_str(&m.start_offset.to_string());
            json.push(',');
            json.push_str(&m.end_offset.to_string());
            json.push(']');
        }
        json.push(']');
        CString::new(json).unwrap_or_else(|_| CString::new("[]").unwrap()).into_raw()
    })
    .unwrap_or_else(|_| CString::new("[]").unwrap().into_raw())
}

#[no_mangle]
pub extern "C" fn otium_free_string(ptr: *mut c_char) {
    if !ptr.is_null() {
        unsafe {
            let _ = CString::from_raw(ptr);
        }
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn test_bridge_arabic_stemming() {
        assert_eq!(bridge_arabic_stem("والكتاب".to_string()), "كتاب");
        assert_eq!(bridge_arabic_stem("المهندسين".to_string()), "مهندس");
    }

    #[test]
    fn test_bridge_find_arabic_matches() {
        let text = "هذا الكتاب مفيد جداً وكتابهم رائع".to_string();
        let matches = bridge_find_arabic_matches(text.clone(), "كتاب".to_string());
        assert_eq!(matches.len(), 2);

        let utf16: Vec<u16> = text.encode_utf16().collect();
        let s0 = String::from_utf16(&utf16[matches[0].start_offset as usize..matches[0].end_offset as usize]).unwrap();
        let s1 = String::from_utf16(&utf16[matches[1].start_offset as usize..matches[1].end_offset as usize]).unwrap();
        assert_eq!(s0, "الكتاب");
        assert_eq!(s1, "وكتابهم");
    }

    #[test]
    fn test_bridge_find_arabic_phrase_and_utf16_surrogates() {
        let text = "📖 قراءة الكِتَابِ المُفِيدِ في المساء".to_string();
        let matches = bridge_find_arabic_matches(text.clone(), "الكتاب المفيد".to_string());
        assert_eq!(matches.len(), 1);

        let utf16: Vec<u16> = text.encode_utf16().collect();
        let slice = String::from_utf16(&utf16[matches[0].start_offset as usize..matches[0].end_offset as usize]).unwrap();
        assert_eq!(slice, "الكِتَابِ المُفِيدِ");
    }

    #[test]
    fn test_bridge_fuzzy_ocr_fallback() {
        let text = "قرأت في المخوطه القديمة اليوم".to_string();
        let matches = bridge_find_arabic_matches(text.clone(), "مخطوطة".to_string());
        assert_eq!(matches.len(), 1);
        let utf16: Vec<u16> = text.encode_utf16().collect();
        let slice = String::from_utf16(&utf16[matches[0].start_offset as usize..matches[0].end_offset as usize]).unwrap();
        assert_eq!(slice, "المخوطه");
    }
}
