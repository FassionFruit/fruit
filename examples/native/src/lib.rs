use std::ffi::c_char;

#[repr(C)]
pub struct Point {
    pub x: i32,
    pub y: i32,
}

#[repr(C)]
pub struct PointArray {
    pub values: [i32; 3],
}

#[repr(C)]
pub union Value {
    pub integer: i32,
    pub decimal: f32,
}

#[repr(C)]
pub struct IntArray {
    pub values: [i32; 3],
}

#[no_mangle]
pub extern "C" fn add(left: i32, right: i32) -> i32 { left + right }

#[no_mangle]
pub extern "C" fn multiply(left: i32, right: i32) -> i32 { left * right }

#[no_mangle]
pub extern "C" fn subtract(left: i32, right: i32) -> i32 { left - right }

#[no_mangle]
pub extern "C" fn get_version() -> *const c_char { c"0.5.0".as_ptr() }

#[no_mangle]
pub unsafe extern "C" fn rust_point_sum(point: *const Point) -> i32 {
    point.as_ref().map_or(0, |point| point.x + point.y)
}

#[no_mangle]
pub unsafe extern "C" fn rust_array_sum(array: *const PointArray) -> i32 {
    array.as_ref().map_or(0, |array| array.values.iter().sum())
}

#[no_mangle]
pub extern "C" fn native_message() -> *const c_char { c"Hello from Rust".as_ptr() }

#[no_mangle]
pub unsafe extern "C" fn native_string_length(value: *const c_char) -> i32 {
    if value.is_null() { return 0; }
    let mut length = 0;
    while *value.add(length) != 0 { length += 1; }
    length as i32
}

#[no_mangle]
pub extern "C" fn native_add(left: i32, right: i32) -> i32 { left + right }

#[no_mangle]
pub unsafe extern "C" fn native_increment(value: *mut i32) -> i32 {
    let Some(value) = value.as_mut() else { return -1; };
    *value += 1;
    *value
}

#[no_mangle]
pub unsafe extern "C" fn native_point_sum(point: *const Point) -> i32 {
    point.as_ref().map_or(0, |point| point.x + point.y)
}

#[no_mangle]
pub unsafe extern "C" fn native_value_integer(value: *const Value) -> i32 {
    value.as_ref().map_or(0, |value| unsafe { value.integer })
}

#[no_mangle]
pub unsafe extern "C" fn native_apply(callback: Option<extern "C" fn(i32) -> i32>, value: i32) -> i32 {
    callback.map_or(0, |callback| callback(value))
}

#[no_mangle]
pub extern "C" fn native_mode(mode: i32) -> i32 { mode }

#[no_mangle]
pub unsafe extern "C" fn native_array_sum(array: *const IntArray) -> i32 {
    array.as_ref().map_or(0, |array| array.values.iter().sum())
}
