use url::Url;

const SITE: &str = "https://civic-lens-beige.vercel.app";
const SECTIONS: [(&str, &str); 5] = [
    ("Home", "/"),
    ("Square", "/issues"),
    ("Report", "/report"),
    ("Score", "/civic-score"),
    ("Profile", "/profile"),
];

#[derive(Debug, PartialEq)]
#[repr(i32)]
enum Destination {
    Block,
    App,
    Browser,
    Dial,
    Mail,
    Map,
}

fn destination(raw: &str) -> Destination {
    use Destination::*;
    if raw.contains('\\') || raw.chars().any(|c| c.is_control() || c.is_whitespace()) {
        return Block;
    }
    let Ok(url) = Url::parse(raw) else {
        return Block;
    };
    if !url.username().is_empty() || url.password().is_some() {
        return Block;
    }
    match url.scheme() {
        "https" if raw == SITE || raw.strip_prefix(SITE).is_some_and(|s| s.starts_with('/')) => App,
        "https" if raw.starts_with("https://") && url.host_str().is_some() => Browser,
        "tel"
            if url.path().chars().all(|c| c.is_ascii_digit() || c == '+')
                && !url.path().is_empty() =>
        {
            Dial
        }
        "mailto" => Mail,
        "geo" => Map,
        _ => Block,
    }
}

fn selected(raw: &str) -> i32 {
    if destination(raw) != Destination::App {
        return -1;
    }
    let Ok(url) = Url::parse(raw) else { return -1 };
    let path = url.path().trim_end_matches('/');
    if matches!(path, "/login" | "/create-account") {
        return 4;
    }
    SECTIONS
        .iter()
        .position(|(_, route)| {
            path == route.trim_end_matches('/')
                || (*route != "/"
                    && path
                        .strip_prefix(route)
                        .is_some_and(|tail| tail.starts_with('/')))
        })
        .map_or(-1, |i| i as i32)
}

// Return a tab's title or canonical URL. Invalid indices fail closed.
fn section(index: i32, title: bool) -> String {
    SECTIONS
        .get(index as usize)
        .map_or_else(String::new, |(label, path)| {
            if title {
                label.to_string()
            } else {
                format!("{SITE}{path}")
            }
        })
}

// Only retry trusted pages, never replay a POST body after a network failure.
fn recovery(raw: &str) -> String {
    if destination(raw) == Destination::App {
        raw.to_owned()
    } else {
        section(0, false)
    }
}

#[cfg(target_os = "android")]
mod android {
    use super::*;
    use jni::{
        objects::{JClass, JString},
        sys::{jboolean, jint, jstring},
        JNIEnv,
    };
    fn read(env: &mut JNIEnv, value: JString) -> String {
        env.get_string(&value).map(Into::into).unwrap_or_default()
    }
    fn output(env: &JNIEnv, text: String) -> jstring {
        env.new_string(text)
            .map(|s| s.into_raw())
            .unwrap_or(std::ptr::null_mut())
    }
    #[no_mangle]
    pub extern "system" fn Java_in_civiclens_app_MainActivity_section(
        env: JNIEnv,
        _: JClass,
        index: jint,
        title: jboolean,
    ) -> jstring {
        output(&env, section(index, title != 0))
    }
    #[no_mangle]
    pub extern "system" fn Java_in_civiclens_app_MainActivity_destination(
        mut env: JNIEnv,
        _: JClass,
        value: JString,
    ) -> jint {
        destination(&read(&mut env, value)) as jint
    }
    #[no_mangle]
    pub extern "system" fn Java_in_civiclens_app_MainActivity_selected(
        mut env: JNIEnv,
        _: JClass,
        value: JString,
    ) -> jint {
        selected(&read(&mut env, value))
    }
    #[no_mangle]
    pub extern "system" fn Java_in_civiclens_app_MainActivity_recovery(
        mut env: JNIEnv,
        _: JClass,
        value: JString,
    ) -> jstring {
        let target = recovery(&read(&mut env, value));
        output(&env, target)
    }
}

#[cfg(test)]
mod tests {
    use super::*;
    #[test]
    fn routes_roundtrip() {
        for i in 0..5 {
            assert_eq!(selected(&section(i, false)), i);
        }
        assert_eq!(selected(&format!("{SITE}/issues/123?mode=map")), 1);
        assert_eq!(selected(&format!("{SITE}/issues-fake")), -1);
        assert_eq!(selected(&format!("{SITE}/login?next=/report")), 4);
        assert_eq!(section(-1, false), "");
    }
    #[test]
    fn isolates_origin() {
        for s in [
            "http://civic-lens-beige.vercel.app",
            "javascript:alert(1)",
            "file:///etc",
            "intent://test",
            "data:text/html,test",
            "https://civic-lens-beige.vercel.app@evil.test/",
            "https://evil.test\\@civic-lens-beige.vercel.app/",
        ] {
            assert_eq!(destination(s), Destination::Block);
        }
        for s in [".example.org/ ", ":444/", ".example.org/"] {
            assert_ne!(destination(&format!("{SITE}{s}")), Destination::App);
        }
    }
    #[test]
    fn outside_links() {
        assert_eq!(
            destination("https://maps.google.com/?q=1,2"),
            Destination::Browser
        );
        assert_eq!(destination("tel:112"), Destination::Dial);
        assert_eq!(destination("geo:0,0"), Destination::Map);
        assert_eq!(destination("mailto:user@example.org"), Destination::Mail);
    }
    #[test]
    fn retries() {
        assert_eq!(recovery("https://example.org"), section(0, false));
        assert_eq!(recovery(&section(2, false)), section(2, false));
    }
}
